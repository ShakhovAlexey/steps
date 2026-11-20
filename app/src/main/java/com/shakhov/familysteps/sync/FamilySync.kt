package com.shakhov.familysteps.sync

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.shakhov.familysteps.data.DayData
import com.shakhov.familysteps.data.DayStore
import com.shakhov.familysteps.data.Prefs
import com.shakhov.familysteps.data.Seg
import com.shakhov.familysteps.tracking.Tracker
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** Сводка участника семьи (документ families/{код}/members/{uid}). */
data class Member(
    val uid: String,
    val name: String,
    val date: String,
    val steps: Int,
    val goal: Int,
    val walkKm: Double,
    val walkMin: Long,
    val vehMin: Long,
    val vehKm: Double,
    val sleepMin: Long,
    val mode: String,
    val updatedAt: Long,
)

object FamilySync {
    private val db get() = FirebaseFirestore.getInstance()
    private val auth get() = FirebaseAuth.getInstance()

    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    suspend fun uid(): String =
        auth.currentUser?.uid ?: auth.signInAnonymously().await().user!!.uid

    fun myUid(): String? = auth.currentUser?.uid

    private fun fam(fid: String) = db.collection("families").document(fid)

    /** Создать семью, вернуть код из 6 символов. */
    suspend fun createFamily(c: Context): String {
        val u = uid()
        repeat(5) {
            val code = (1..6).map { ALPHABET.random() }.joinToString("")
            val ref = fam(code)
            val exists = runCatching { ref.get().await().exists() }.getOrDefault(false)
            if (!exists) {
                ref.set(mapOf("createdBy" to u, "createdAt" to System.currentTimeMillis())).await()
                Prefs.setFamilyId(c, code)
                push(c)
                return code
            }
        }
        error("Не удалось создать код")
    }

    /** Войти в семью по коду. */
    suspend fun joinFamily(c: Context, rawCode: String): Boolean {
        uid()
        val code = rawCode.trim().uppercase()
        if (code.length != 6) return false
        val ok = fam(code).get().await().exists()
        if (!ok) return false
        Prefs.setFamilyId(c, code)
        push(c)
        return true
    }

    suspend fun leave(c: Context) {
        val fid = Prefs.familyId(c) ?: return
        val u = myUid()
        Prefs.setFamilyId(c, null)
        if (u != null) runCatching { fam(fid).collection("members").document(u).delete().await() }
    }

    /** Отправить сегодняшнюю сводку и почасовые данные. */
    suspend fun push(c: Context) {
        val fid = Prefs.familyId(c) ?: return
        val u = uid()
        val stride = Prefs.strideCm(c)
        val today = DayStore.today()
        val d = DayStore.get(c, today)
        val member = fam(fid).collection("members").document(u)
        member.set(
            mapOf(
                "name" to Prefs.name(c),
                "date" to today,
                "steps" to d.steps,
                "goal" to Prefs.goal(c),
                "walkKm" to d.walkKm(stride),
                "walkMin" to d.walkSec / 60,
                "vehMin" to d.vehSec / 60,
                "vehKm" to d.vehM / 1000.0,
                "bikeMin" to d.bikeSec / 60,
                "bikeKm" to d.bikeM / 1000.0,
                "sleepMin" to d.sleepMin(),
                "mode" to Tracker.mode.value.name,
                "updatedAt" to System.currentTimeMillis(),
            ),
            SetOptions.merge()
        ).await()
        // история: сегодня и вчера (вчера мог дописаться сон или поздние шаги)
        for (day in listOf(d, DayStore.get(c, java.time.LocalDate.now().minusDays(1).toString()))) {
            member.collection("days").document(day.date).set(dayMap(day, stride)).await()
        }
    }

    private fun dayMap(d: DayData, stride: Int) = mapOf(
        "date" to d.date,
        "steps" to d.steps,
        "hSteps" to d.hSteps.toList(),
        "walkKm" to d.walkKm(stride),
        "walkSec" to d.walkSec,
        "vehSec" to d.vehSec,
        "vehM" to d.vehM,
        "bikeSec" to d.bikeSec,
        "bikeM" to d.bikeM,
        "sleepMin" to d.sleepMin(),
        "sleep" to d.sleep.map { mapOf("s" to it.start, "e" to it.end) },
    )

    /** Живой список участников семьи. */
    fun members(fid: String): Flow<List<Member>> = callbackFlow {
        runCatching { uid() }
        val reg = fam(fid).collection("members").addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            val list = snap.documents.map { s ->
                Member(
                    uid = s.id,
                    name = s.getString("name") ?: "?",
                    date = s.getString("date") ?: "",
                    steps = (s.getLong("steps") ?: 0).toInt(),
                    goal = (s.getLong("goal") ?: 10000).toInt(),
                    walkKm = s.getDouble("walkKm") ?: 0.0,
                    walkMin = s.getLong("walkMin") ?: 0,
                    vehMin = s.getLong("vehMin") ?: 0,
                    vehKm = s.getDouble("vehKm") ?: 0.0,
                    sleepMin = s.getLong("sleepMin") ?: 0,
                    mode = s.getString("mode") ?: "",
                    updatedAt = s.getLong("updatedAt") ?: 0,
                )
            }
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    /** История участника за последние n дней. */
    suspend fun memberDays(fid: String, uid: String, n: Int): List<DayData> {
        val snap = fam(fid).collection("members").document(uid).collection("days")
            .orderBy("date", Query.Direction.DESCENDING).limit(n.toLong()).get().await()
        return snap.documents.map { s ->
            DayData(s.getString("date") ?: s.id).apply {
                steps = (s.getLong("steps") ?: 0).toInt()
                (s.get("hSteps") as? List<*>)?.forEachIndexed { i, v ->
                    if (i < 24) hSteps[i] = (v as? Number)?.toInt() ?: 0
                }
                walkKmFixed = s.getDouble("walkKm")
                walkSec = s.getLong("walkSec") ?: 0
                vehSec = s.getLong("vehSec") ?: 0
                vehM = s.getDouble("vehM") ?: 0.0
                bikeSec = s.getLong("bikeSec") ?: 0
                bikeM = s.getDouble("bikeM") ?: 0.0
                (s.get("sleep") as? List<*>)?.forEach { x ->
                    val m = x as? Map<*, *> ?: return@forEach
                    val st = (m["s"] as? Number)?.toLong(); val en = (m["e"] as? Number)?.toLong()
                    if (st != null && en != null) sleep.add(Seg(st, en))
                }
            }
        }
    }
}
