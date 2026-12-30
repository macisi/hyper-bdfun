package com.aritxonly.bdfun.infra.bili.message

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.ChatPreferenceAction
import com.aritxonly.bdfun.core.domain.ChatUploadedImage
import com.aritxonly.bdfun.core.domain.SessionAction
import com.aritxonly.bdfun.core.model.message.ChatMessage
import com.aritxonly.bdfun.core.model.message.ImSetting
import com.aritxonly.bdfun.core.model.message.MessageSession
import com.aritxonly.bdfun.core.model.message.MessageSessionPreferences
import com.aritxonly.bdfun.core.testing.FakeClock
import com.aritxonly.bdfun.infra.bili.BILI_API
import com.aritxonly.bdfun.infra.bili.BILI_VC
import com.aritxonly.bdfun.infra.bili.BiliException
import com.aritxonly.bdfun.infra.bili.biliDataForTest
import com.aritxonly.bdfun.infra.bili.biliOutcome
import com.aritxonly.bdfun.infra.bili.jsonResponse
import com.aritxonly.bdfun.infra.bili.subtitleCodec
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.Base64

class BiliImClientTest {
    private val clock = FakeClock(1_700_000_000_000L)
    private val transport = FakeImTransport()
    private val client = BiliImClient(transport, clock = clock, devIdGenerator = { "fixed-dev-id" })

    private fun sampleSession(
        talkerId: Long = 42L,
        pinned: Boolean = false,
        muted: Boolean = false,
        unread: Int = 2,
        maxSeqno: Long = 88L,
        identity: String = "",
    ) = MessageSession(
        id = "1_$talkerId",
        talkerId = talkerId,
        sessionType = 1,
        name = "测试用户",
        avatar = "",
        preview = "你好",
        time = 100L,
        unread = unread,
        isSystem = false,
        preferences = MessageSessionPreferences(pinned = pinned, muted = muted, identity = identity),
        maxSeqno = maxSeqno,
    )

    @Test fun webOnlyInboxPaginatesSessionsEnrichesBlankNamesAndGuardsSecondaryFold() = runBlocking {
        transport.useWebOnly(mid = 100L, csrf = "csrf-w")
        transport.userBriefs[77L] = "补全昵称" to "https://i0.hdslb.com/u77.jpg"
        transport.httpHandler = { call ->
            assertEquals("/session_svr/v1/session_svr/get_sessions", call.path)
            assertTrue(call.signed)
            assertEquals("1", call.params["session_type"])
            assertEquals("1", call.params["group_fold"])
            assertEquals("0", call.params["build"])
            if (call.params["session_ts"] == null) {
                JSONObject("""{"code":0,"data":{"has_more":1,"session_list":[{"talker_id":77,"session_type":1,"session_ts":5000000,"max_seqno":9}]}}""")
            } else {
                assertEquals("5000000", call.params["session_ts"])
                JSONObject("""{"code":0,"data":{"has_more":0,"session_list":[{"talker_id":88,"session_type":1,"session_ts":3000000,"account_info":{"name":"已有名字","pic_url":"http://i0.hdslb.com/u88.jpg"}}]}}""")
            }
        }
        val first = client.inbox(cursor = null, pageType = 1)
        assertEquals("补全昵称", first.sessions.single().name)
        assertEquals("5000000", first.cursor)
        assertEquals(listOf(77L), transport.userBriefCalls)

        val second = client.inbox(cursor = first.cursor, pageType = 1)
        assertEquals("已有名字", second.sessions.single().name)
        assertEquals("https://i0.hdslb.com/u88.jpg", second.sessions.single().avatar)
        assertNull(second.cursor)
        assertTrue(transport.grpcCalls.isEmpty())

        assertBiliError(-101) { client.inbox(cursor = null, pageType = 2) }
        assertEquals(Outcome.Failure(AppError.LoginExpired), biliOutcome { client.inbox(cursor = null, pageType = 2) })
    }

    @Test fun appGrpcInboxRoutesPrimaryAndSecondaryPagesWithOpaqueCursor() = runBlocking {
        transport.useAppGrpc()
        transport.grpcHandler = { call ->
            when (call.method) {
                "SessionMain" -> JSONObject(
                    """{"pagination_params":{"has_more":true,"offsets":[{"key":1,"value":{"normal_offset":55}}]},""" +
                        """"sessions":[{"id":{"private_id":{"talker_uid":42}},"session_info":{"session_name":"甲"},"timestamp":12000000}]}""",
                )
                "SessionSecondary" -> {
                    assertEquals(3, call.payload.getInt("page_type"))
                    JSONObject("""{"pagination_params":{"has_more":false},"sessions":[{"id":{"private_id":{"talker_uid":99}},"session_info":{"session_name":"折叠用户"},"timestamp":6000000}]}""")
                }
                else -> error("unexpected ${call.method}")
            }
        }
        val main = client.inbox(cursor = null, pageType = 1)
        assertEquals("甲", main.sessions.single().name)
        val cursor = checkNotNull(main.cursor)

        val secondary = client.inbox(cursor = cursor, pageType = 3)
        assertEquals("折叠用户", secondary.sessions.single().name)
        assertNull(secondary.cursor)
        assertEquals(55, transport.grpcCalls.last().payload.getJSONObject("pagination_params")
            .getJSONArray("offsets").getJSONObject(0).getJSONObject("value").getInt("normal_offset"))
    }

    @Test fun historyRoutesWebSyncAndAppGrpcAndSynthesizesMissingMinSeqno() = runBlocking {
        val session = sampleSession(talkerId = 55L)
        transport.useWebOnly(mid = 100L)
        transport.httpHandler = { call ->
            assertEquals("/svr_sync/v1/svr_sync/fetch_session_msgs", call.path)
            assertTrue(call.signed)
            assertEquals("90", call.params["end_seqno"])
            assertEquals("0", call.params["begin_seqno"])
            JSONObject("""{"code":0,"data":{"has_more":1,"min_seqno":70,"messages":[{"msg_key":11,"msg_seqno":70,"sender_uid":100,"msg_type":1,"content":"{\"content\":\"网页消息\"}"}]}}""")
        }
        val webPage = client.history(session, before = 90L)
        assertEquals("网页消息", webPage.items.single().text)
        assertTrue(webPage.items.single().isMine)
        assertEquals(70L, webPage.next)

        transport.useAppGrpc(mid = 100L)
        transport.grpcHandler = { call ->
            assertEquals("SyncFetchSessionMsgs", call.method)
            assertEquals(80L, call.payload.getLong("end_seqno"))
            JSONObject("""{"has_more":1,"messages":[{"msg_key":21,"msg_seqno":65,"sender_uid":55,"msg_type":1,"content":"{\"content\":\"App消息\"}"}]}""")
        }
        val appPage = client.history(session, before = 80L)
        assertEquals("App消息", appPage.items.single().text)
        assertFalse(appPage.items.single().isMine)
        assertEquals(65L, appPage.next)
    }

    @Test fun sendTextImageAndShareRouteAcrossWebOnlyAndAppGrpc() = runBlocking {
        val session = sampleSession(talkerId = 66L)
        val image = ChatUploadedImage("https://i0.hdslb.com/a.png", 100, 200, 8.0, "png")

        transport.useWebOnly(mid = 100L, csrf = "csrf-1")
        assertFalse(client.sendText(session, "   "))
        assertFalse(client.shareToFriend(66L, "  ", aid = 0L, epId = 0L))
        assertTrue(transport.httpCalls.isEmpty())

        assertTrue(client.sendText(session, "你好"))
        assertTrue(client.sendImage(session, image))
        assertTrue(client.shareToFriend(66L, "", aid = 12345L, epId = 0L))
        assertTrue(client.shareToFriend(66L, "", aid = 0L, epId = 678L))
        assertEquals(listOf("1", "2", "7", "7"), transport.httpCalls.map { it.params["msg[msg_type]"] })
        assertEquals("1700000000", transport.httpCalls.first().params["msg[timestamp]"])
        assertEquals("fixed-dev-id", transport.httpCalls.first().params["msg[dev_id]"])
        assertEquals(5, JSONObject(transport.httpCalls[2].params.getValue("msg[content]")).getInt("source"))
        assertEquals(16, JSONObject(transport.httpCalls[3].params.getValue("msg[content]")).getInt("source"))

        transport.clearRecorded()
        transport.useAppGrpc(mid = 100L)
        assertTrue(client.sendText(session, "gRPC文本"))
        assertTrue(client.sendImage(session, image))
        assertTrue(client.shareToFriend(66L, "纯文本分享", aid = 0L, epId = 0L))
        assertTrue(client.shareToFriend(66L, "", aid = 999L, epId = 0L))
        assertEquals(listOf(1, 2, 1, 7), transport.grpcCalls.map { it.payload.getJSONObject("msg").getInt("msg_type") })
    }

    @Test fun withdrawSupportsWebOnlyAndAppGrpcWithoutRawIllegalStateException() = runBlocking {
        val session = sampleSession(talkerId = 88L)
        val mine = ChatMessage(id = 9001L, senderId = 100L, timestamp = 1L, text = "我的消息", isMine = true)
        val others = mine.copy(isMine = false)
        val alreadyWithdrawn = mine.copy(withdrawn = true)

        transport.useWebOnly(mid = 100L, csrf = "csrf-recall")
        assertBiliError(-400) { client.withdraw(session, others) }
        assertBiliError(-400) { client.withdraw(session, alreadyWithdrawn) }

        client.withdraw(session, mine)
        val webCall = transport.httpCalls.single()
        assertEquals("/web_im/v1/web_im/send_msg", webCall.path)
        assertEquals("POST", webCall.method)
        assertEquals("5", webCall.params["msg[msg_type]"])
        assertEquals("9001", webCall.params["msg[content]"])

        transport.useWebOnly(mid = 100L, csrf = "")
        assertBiliError(-101) { client.withdraw(session, mine) }

        transport.clearRecorded()
        transport.useAppGrpc(mid = 100L)
        client.withdraw(session, mine)
        val grpcMsg = transport.grpcCalls.single().payload.getJSONObject("msg")
        assertEquals(5, grpcMsg.getInt("msg_type"))
        assertEquals("9001", grpcMsg.getString("content"))
    }

    @Test fun pinAndUnpinDeduplicateAndLocalizeUnPinSessionProtoQuirk() = runBlocking {
        transport.useWebOnly(mid = 100L, csrf = "csrf-pin")
        client.mutateSession(sampleSession(talkerId = 50L, pinned = false), SessionAction.Pin)
        client.setChatPreference(50L, ChatPreferenceAction.Pin, enabled = false)
        assertEquals(listOf("0", "1"), transport.httpCalls.map { it.params["op_type"] })
        assertTrue(transport.httpCalls.all { it.path == "/session_svr/v1/session_svr/set_top" && it.signed })

        transport.clearRecorded()
        transport.useAppGrpc(mid = 100L)
        val foldedIdentity = """{"fold_id":{"type":4}}"""
        client.mutateSession(sampleSession(talkerId = 0L, pinned = false, identity = foldedIdentity), SessionAction.Pin)
        client.mutateSession(sampleSession(talkerId = 50L, pinned = true), SessionAction.Pin)
        client.setChatPreference(70L, ChatPreferenceAction.Pin, enabled = false)

        assertEquals(listOf("PinSession", "UnpinSession", "UnpinSession"), transport.grpcCalls.map { it.method })
        assertEquals(listOf("PinSessionReq", "UnPinSessionReq", "UnPinSessionReq"), transport.grpcCalls.map { it.requestType })
        assertEquals(4, transport.grpcCalls[0].payload.getJSONObject("session_id").getJSONObject("fold_id").getInt("type"))
        assertEquals(50L, transport.grpcCalls[1].payload.getJSONObject("session_id").getJSONObject("private_id").getLong("talker_uid"))
        assertEquals(70L, transport.grpcCalls[2].payload.getJSONObject("session_id").getJSONObject("private_id").getLong("talker_uid"))
    }

    @Test fun mutePushBlockAcknowledgeClearInboxAndPreferencesStayConsistent() = runBlocking {
        transport.useWebOnly(mid = 100L, csrf = "csrf-m")
        client.mutateSession(sampleSession(talkerId = 60L, muted = false), SessionAction.Mute)
        client.setChatPreference(60L, ChatPreferenceAction.Mute, enabled = false)
        assertEquals(listOf("1", "0"), transport.httpCalls.map { it.params["setting"] })
        assertTrue(transport.httpCalls.all { it.path == "/link_setting/v1/link_setting/set_msg_dnd" })

        transport.clearRecorded()
        client.setChatPreference(60L, ChatPreferenceAction.Push, enabled = true)
        client.setChatPreference(60L, ChatPreferenceAction.Block, enabled = true)
        assertEquals(BILI_VC to "/link_setting/v1/link_setting/set_push_ss", transport.httpCalls[0].let { it.base to it.path })
        assertEquals(BILI_API to "/x/relation/modify", transport.httpCalls[1].let { it.base to it.path })

        transport.clearRecorded()
        assertTrue(client.readInbox(1, listOf(sampleSession(talkerId = 60L, unread = 3, maxSeqno = 120L))))
        assertEquals("/session_svr/v1/session_svr/update_ack", transport.httpCalls.single().path)
        assertEquals("120", transport.httpCalls.single().params["ack_seqno"])
        assertBiliError(-400) { client.acknowledgeSessions(listOf(sampleSession(unread = 1, maxSeqno = 0L))) }
        assertBiliError(-101) { client.clearInbox(pageType = 2) }

        transport.httpHandler = { call ->
            when (call.path) {
                "/link_setting/v1/link_setting/get_session_ss" -> JSONObject("""{"code":0,"data":{"show_push_setting":1,"push_setting":0,"follow_status":128}}""")
                "/link_setting/v1/link_setting/get_msg_dnd" -> JSONObject("""{"code":0,"data":{"uid_settings":[{"setting":1}]}}""")
                "/x/im/user_infos" -> JSONObject("""{"code":0,"data":[{"name":"好友","face":"http://i0.hdslb.com/f.jpg"}]}""")
                else -> JSONObject("""{"code":0,"data":{}}""")
            }
        }
        val webPrefs = client.chatPreferences(60L)
        assertNull(webPrefs.pinned)
        assertNull(webPrefs.pinError)
        assertTrue(webPrefs.muted && webPrefs.blocked && webPrefs.push == true)

        transport.useAppGrpc(mid = 100L)
        transport.grpcHandler = { call ->
            when (call.method) {
                "ClearUnread", "DeleteSessionList" -> JSONObject()
                "SessionUpdate" -> JSONObject("""{"session":{"is_pinned":true}}""")
                else -> error("unexpected ${call.method}")
            }
        }
        assertTrue(client.readInbox(2, emptyList()))
        client.clearInbox(2)
        assertEquals(true, client.chatPreferences(60L).pinned)
    }

    @Test fun settingsAndKeywordsEnforceAppCapabilityGuardAndExecuteInAppGrpc() = runBlocking {
        val sampleSetting = ImSetting(
            key = 1,
            title = "消息提醒",
            enabled = true,
            token = """{"switch":{"switch_on":true,"title":"消息提醒"}}""",
        )
        transport.useWebOnly()
        assertBiliError(-101) { client.settings(1) }
        assertBiliError(-101) { client.setSetting(sampleSetting, enabled = false, choice = null) }
        assertBiliError(-101) { client.keywords() }
        assertBiliError(-101) { client.addKeyword("广告") }
        assertBiliError(-101) { client.deleteKeyword("广告") }

        transport.useAppGrpc()
        transport.grpcHandler = { call ->
            when (call.method) {
                "GetImSettings" -> JSONObject("""{"page_title":"消息设置","settings":[{"key":1,"value":{"switch":{"switch_on":true,"title":"消息提醒"}}}]}""")
                "KeywordBlockingList" -> JSONObject("""{"items":[{"keyword":"测试词"}],"list_limit":50,"char_limit":20,"list_limit_text":"上限50"}""")
                "SetImSettings", "KeywordBlockingAdd", "KeywordBlockingDelete" -> JSONObject()
                else -> error("unexpected ${call.method}")
            }
        }
        assertEquals("消息设置", client.settings(1).title)
        client.setSetting(sampleSetting, enabled = false, choice = null)
        assertEquals(listOf("测试词"), client.keywords().keywords)
        client.addKeyword("新词")
        client.deleteKeyword("测试词")
        assertEquals(
            listOf("GetImSettings", "SetImSettings", "KeywordBlockingList", "KeywordBlockingAdd", "KeywordBlockingDelete"),
            transport.grpcCalls.map { it.method },
        )
    }

    @Test fun wireTransportNormalizesMissingTokenMinus663HttpErrorsAndPreservesNonImGrpcSeam() = runBlocking {
        var mode = "663"
        val (bili, jar) = biliDataForTest(cookies = mapOf("buvid3" to "B3")) { request ->
            when {
                request.url.encodedPath == "/bilibili.community.service.dm.v1.DM/DmView" -> {
                    val item = JSONObject().put("id", 1).put("lan", "ai-zh").put("lan_doc", "中文").put("subtitle_url", "https://s.bilibili.com/1.json")
                    val bytes = subtitleCodec.encode(
                        "bilibili.community.service.dm.v1.DmViewReply",
                        JSONObject().put("subtitle", JSONObject().put("subtitles", JSONArray().put(item))),
                    )
                    grpcFrameResponse(request, bytes)
                }
                request.url.encodedPath == "/x/player/wbi/v2" -> jsonResponse(request, """{"code":0,"data":{}}""")
                request.url.encodedPath == "/bilibili.app.dynamic.v1.Dynamic/DynRed" -> {
                    val bytes = imCodec.encode("bilibili.app.dynamic.v1.DynRedReply", JSONObject().put("dyn_red_item", JSONObject().put("count", 3)))
                    grpcFrameResponse(request, bytes)
                }
                mode == "663" -> {
                    val statusBytes = ByteArrayOutputStream().apply {
                        varint(8); varint(-663L)
                        val msg = "鉴权失败".toByteArray()
                        varint(18); varint(msg.size.toLong()); write(msg)
                    }.toByteArray()
                    Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .header("grpc-status", "16")
                        .header("grpc-status-details-bin", Base64.getEncoder().encodeToString(statusBytes))
                        .body(ByteArray(0).toResponseBody("application/grpc".toMediaType())).build()
                }
                mode == "502" -> Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(502).message("Bad Gateway")
                    .body(ByteArray(0).toResponseBody("application/grpc".toMediaType())).build()
                mode == "412" -> Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(412).message("Precondition Failed")
                    .body(ByteArray(0).toResponseBody("application/grpc".toMediaType())).build()
                else -> error("unexpected $mode ${request.url}")
            }
        }
        // 未登录时全部 3 个 IM 仓储统一返回结构化 LoginExpired，且匿名字幕 DmView 仍可正常复用 grpcRequest。
        assertEquals(Outcome.Failure(AppError.LoginExpired), bili.messageSessions.inbox(null, 1))
        assertEquals(Outcome.Failure(AppError.LoginExpired), bili.privateChat.page(sampleSession()))
        assertEquals(Outcome.Failure(AppError.LoginExpired), bili.messageManagement.keywords())
        assertEquals("https://s.bilibili.com/1.json", bili.videoMetadata.subtitles(aid = 1L, cid = 2L).let { (it as Outcome.Success).value.single().url })

        jar.put("SESSDATA", "sess"); jar.put("DedeUserID", "100"); jar.put("bili_jct", "csrf"); jar.put("access_key", "ak-old")
        assertEquals(Outcome.Success(3), bili.dynamicBadge.redCount())

        val auth663 = bili.messageSessions.inbox(null, 1)
        assertTrue(auth663 is Outcome.Failure && auth663.error is AppError.Unknown &&
            (auth663.error as AppError.Unknown).message.contains("(-663)"))

        mode = "502"
        assertEquals(Outcome.Failure(AppError.Network("消息服务 HTTP 502")), bili.privateChat.page(sampleSession()))

        mode = "412"
        val risk = bili.messageManagement.settings(1)
        assertTrue(risk is Outcome.Failure && risk.error is AppError.RiskControl)
    }

    private suspend fun assertBiliError(expectedCode: Int, block: suspend () -> Unit): BiliException {
        try {
            block()
            fail("expected BiliException($expectedCode)")
        } catch (e: BiliException) {
            assertEquals(expectedCode, e.code)
            return e
        }
        error("unreachable")
    }

    private fun grpcFrameResponse(request: Request, payload: ByteArray): Response {
        val frame = ByteBuffer.allocate(5 + payload.size).put(0).putInt(payload.size).put(payload).array()
        return Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .header("grpc-status", "0").body(frame.toResponseBody("application/grpc".toMediaType())).build()
    }
}
