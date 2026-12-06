package com.afilishop.app.data

import com.afilishop.app.model.*
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.*
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/** Same database and broadcast topics as AgoraLive.tsx and LiveChat.tsx. */
internal fun observeNativeLive(client: SupabaseClient, liveId: String, entrance: LiveEntrance, accessToken: suspend () -> String): Flow<LiveUpdate> = channelFlow {
    val database = client.channel("native-live-$liveId")
    val broadcast = client.channel("live-bc-$liveId")
    val rooms = database.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
        table = "lives"; filter("id", FilterOperator.EQ, liveId)
    }
    val deletions = database.postgresChangeFlow<PostgresAction.Delete>("public") { table = "lives" }
    launch(start = CoroutineStart.UNDISPATCHED) {
        deletions.collect { if (it.oldRecord["id"]?.toString()?.trim('"') == liveId) send(LiveUpdate.Removed) }
    }
    val chats = database.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
        table = "live_chat_messages"; filter("live_id", FilterOperator.EQ, liveId)
    }
    val gifts = database.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
        table = "live_gift_sends"; filter("live_id", FilterOperator.EQ, liveId)
    }
    // Collect before subscribing so the first events cannot fall into a join gap.
    launch(start = CoroutineStart.UNDISPATCHED) { rooms.collect { it.decodeRecordOrNull<LiveRoom>()?.let { row -> send(LiveUpdate.Room(row)) } } }
    launch(start = CoroutineStart.UNDISPATCHED) { chats.collect { it.decodeRecordOrNull<LiveChatRow>()?.let { row -> send(LiveUpdate.Chat(row)) } } }
    launch(start = CoroutineStart.UNDISPATCHED) { gifts.collect { it.decodeRecordOrNull<LiveGiftSend>()?.let { row -> send(LiveUpdate.Gift(row)) } } }
    launch(start = CoroutineStart.UNDISPATCHED) { broadcast.broadcastFlow<LiveEntrance>("join").collect { send(LiveUpdate.Entrance(it)) } }
    launch(start = CoroutineStart.UNDISPATCHED) { broadcast.broadcastFlow<LiveEntrance>("follow").collect { send(LiveUpdate.Entrance(it, follow = true)) } }
    try {
        check(withTimeoutOrNull(20_000) {
            database.subscribe(blockUntilSubscribed = true)
            broadcast.subscribe(blockUntilSubscribed = true)
            true
        } == true) { "Realtime subscription timed out" }
        launch {
            database.status.collect { if (it == RealtimeChannel.Status.SUBSCRIBED) send(LiveUpdate.Subscribed) }
        }
        broadcast.broadcast(event = "join", message = entrance)
        launch {
            var previous: String? = null
            while (true) {
                val token = accessToken()
                if (token != previous) {
                    database.updateAuth(token)
                    broadcast.updateAuth(token)
                    previous = token
                }
                delay(25_000)
            }
        }
        awaitCancellation()
    } finally {
        withContext(NonCancellable) {
            runCatching { withTimeout(3_000) { client.realtime.removeChannel(database) } }
            runCatching { withTimeout(3_000) { client.realtime.removeChannel(broadcast) } }
        }
    }
}
