package org.teyoo.xitijiapp

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** 后端接口封装，路径与小程序 utils/api.ts 一一对应。 */
object Api {
    /** 小程序里是 127.0.0.1:7088；模拟器/真机需先执行 adb reverse tcp:7088 tcp:7088。 */
    const val BASE_URL = "http://192.168.3.36:7088"

    private const val API_CAPTCHA = "/background/createImageCode/sq.do"
    private const val API_LOGIN = "/background/login/sq.do"
    private const val API_REGISTER = "/background/register/sq.do"
    private const val API_PROVINCE = "/background/province/list.do"
    private const val API_CITY = "/background/province/city/sq.do"
    private const val API_COUNTRY = "/background/city/country/sq.do"
    private const val API_CHILD_LIST = "/background/child/list.do"
    private const val API_JOINED_CLASSES = "/background/get/child/joined/classes.do"
    private const val API_SURVEY_LIST = "/background/scan/child/survey.do"
    private const val API_CHILD_ADD = "/background/child/add.do"
    private const val API_JOIN_CLASS = "/background/join/class/step_2/sq.do"
    private const val API_ACCOUNT_INFO = "/background/account/info.do"
    private const val API_ACCOUNT_UPDATE = "/background/account/update.do"
    private const val API_DOWNLOAD = "/background/error/subject/app/download/sq/sq.do"
    private const val API_SUBMIT_SUBJECTS = "/background/submit/subjects/sq.do"
    private const val API_CHILD_DETAIL = "/background/child/detail.do"
    private const val API_CHILD_UPDATE = "/background/child/update.do"
    private const val API_TOPIC = "/background/get/subject/by/exercise/code.do"

    private const val UUID_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"

    private val executor = Executors.newCachedThreadPool()
    private val main = Handler(Looper.getMainLooper())

    class ApiException(message: String) : Exception(message)
    class Unauthorized : Exception("登录已失效，请重新登录")

    fun uuid16(): String {
        val sb = StringBuilder(16)
        for (i in 0 until 16) sb.append(UUID_CHARS[(Math.random() * UUID_CHARS.length).toInt()])
        return sb.toString()
    }

    fun captchaUrl(uuid: String): String =
        "$BASE_URL$API_CAPTCHA?d=$uuid&t=${System.currentTimeMillis()}"

    /** 在后台线程执行，结果回到主线程。 */
    fun <T> onBg(work: () -> T, onOk: (T) -> Unit, onErr: (Exception) -> Unit) {
        executor.execute {
            try {
                val result = work()
                main.post { onOk(result) }
            } catch (e: Exception) {
                main.post { onErr(e) }
            }
        }
    }

    // ────────────────────────── 登录 / 注册 ──────────────────────────

    fun login(phone: String, passwd: String, codeMa: String, uuid: String): JSONObject =
        post(API_LOGIN, JSONObject().apply {
            put("phone", phone)
            put("passwd", passwd)
            put("codeMa", codeMa)
            put("uuid", uuid)
        })

    fun register(body: JSONObject): JSONObject = post(API_REGISTER, body)

    // ────────────────────────── 省 / 市 / 区 ──────────────────────────

    fun provinces(): JSONObject = post(API_PROVINCE, JSONObject())

    fun cities(provinceCode: String): JSONObject =
        post(API_CITY, JSONObject().put("code", provinceCode))

    fun countries(cityCode: String): JSONObject =
        post(API_COUNTRY, JSONObject().put("code", cityCode))

    // ────────────────────────── 孩子 / 班级 ──────────────────────────

    fun childList(userCode: String): JSONObject = authPost(API_CHILD_LIST, JSONObject().apply {
        put("userCode", userCode)
    })

    fun joinedClasses(childCode: String): JSONObject = authPost(API_JOINED_CLASSES, JSONObject().apply {
        put("childCode", childCode)
    })

    fun surveyMappings(userCode: String, childCode: String, pageNum: Int, pageSize: Int = 10): JSONObject =
        authPost(API_SURVEY_LIST, JSONObject().apply {
            put("userCode", userCode)
            put("childCode", childCode)
            put("pageNum", pageNum)
            put("pageSize", pageSize)
        })

    fun addChild(
        userCode: String,
        studentName: String,
        classLevel: String,
        province: String,
        city: String,
        country: String,
        gender: String,
        cardId: String,
        schoolCode: String
    ): JSONObject = authPost(API_CHILD_ADD, JSONObject().apply {
        put("userCode", userCode)
        put("studentName", studentName)
        put("classLevel", classLevel)
        put("province", province)
        put("city", city)
        put("country", country)
        put("gender", gender)
        put("cardId", cardId)
        put("schoolCode", schoolCode)
    })

    fun joinClass(classCode: String, childCode: String, schoolCode: String): JSONObject =
        authPost(API_JOIN_CLASS, JSONObject().apply {
            put("classCode", classCode)
            put("childCode", childCode)
            put("schoolCode", schoolCode)
        })

    fun childDetail(childCode: String): JSONObject = authPost(API_CHILD_DETAIL, JSONObject().apply {
        put("childCode", childCode)
    })

    fun updateChild(body: JSONObject): JSONObject = authPost(API_CHILD_UPDATE, body)

    // ────────────────────────── 账号 ──────────────────────────

    fun accountInfo(): JSONObject = authPost(API_ACCOUNT_INFO, JSONObject())

    fun updateAccount(fields: JSONObject): JSONObject {
        fields.put("token", Session.token)
        return authPost(API_ACCOUNT_UPDATE, fields)
    }

    // ────────────────────────── 题目 / 提交 / 下载 ──────────────────────────

    fun topic(exerciseCode: String): JSONObject = authPost(API_TOPIC, JSONObject().apply {
        put("exercise_code", exerciseCode)
    })

    fun submitSubjects(childCode: String, subjectCodes: String, classCode: String): JSONObject =
        authPost(API_SUBMIT_SUBJECTS, JSONObject().apply {
            put("childCode", childCode)
            put("subjectCodes", subjectCodes)
            put("classCode", classCode)
        })

    /** 导出 Markdown 二进制；业务失败用 HTTP 2001 表达（同小程序）。 */
    fun downloadErrors(
        childCode: String,
        course: String,
        starttime: String,
        endtime: String
    ): ByteArray {
        val body = JSONObject().apply {
            put("token", Session.token)
            put("childCode", childCode)
            put("course", course)
            put("starttime", starttime)
            put("endtime", endtime)
        }
        val (status, bytes) = requestBytes(API_DOWNLOAD, body, auth = true)
        if (status == 401) throw Unauthorized()
        if (status != 200) throw ApiException("该范围内没有错题，换个科目或时间试试")
        if (bytes.isEmpty()) throw ApiException("该范围内没有错题，换个科目或时间试试")
        return bytes
    }

    // ────────────────────────── 验证码图片 ──────────────────────────

    fun loadImage(url: String): Bitmap? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("Cache-Control", "no-cache")
            }
            if (conn.responseCode != 200) return null
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.isEmpty()) null else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    // ────────────────────────── 内部实现 ──────────────────────────

    private fun authPost(path: String, body: JSONObject): JSONObject {
        body.put("token", Session.token)
        return post(path, body, auth = true)
    }

    fun post(path: String, body: JSONObject, auth: Boolean = false): JSONObject {
        val (status, bytes) = requestBytes(path, body, auth)
        if (status == 401) throw Unauthorized()
        val text = String(bytes, Charsets.UTF_8)
        val json = try {
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } catch (e: Exception) {
            throw ApiException(if (status == 200) "数据解析失败" else "服务器返回 $status")
        }
        if (status != 200) {
            val msg = json.optString("msg", "")
            throw ApiException(msg.ifBlank { "服务器返回 $status" })
        }
        return json
    }

    private fun requestBytes(path: String, body: JSONObject, auth: Boolean): Pair<Int, ByteArray> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (auth) setRequestProperty("token", Session.token)
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            status to bytes
        } catch (e: IOException) {
            throw ApiException("网络异常，请检查网络后重试")
        } finally {
            conn?.disconnect()
        }
    }
}

// ────────────────────────── JSON 小工具 ──────────────────────────

fun JSONObject.str(key: String): String = optString(key, "").let { if (it == "null") "" else it }

fun JSONObject.intOr(key: String, def: Int): Int = if (has(key) && !isNull(key)) optInt(key, def) else def

fun JSONObject.list(key: String): List<JSONObject> {
    val arr = optJSONArray(key) ?: return emptyList()
    return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
}

fun JSONArray.objects(): List<JSONObject> =
    (0 until length()).mapNotNull { optJSONObject(it) }

fun JSONObject.resultCode(): Int = intOr("code", 0)
fun JSONObject.resultMsg(): String = str("msg")
fun JSONObject.resultData(): JSONObject? = optJSONObject("data")
fun JSONObject.resultArray(): List<JSONObject> = list("data")
