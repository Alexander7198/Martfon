package com.example.martfon

import com.example.martfon.domain.model.MessageReaction
import com.example.martfon.domain.model.QUICK_REACTIONS
import com.example.martfon.domain.model.toggleReaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Юнит-тесты реакций на сообщения (не требуют Android-платформы):
 *  - [QUICK_REACTIONS] — набор быстрых реакций для контекстного меню;
 *  - [MessageReaction.reactedBy] — определение «своей» реакции;
 *  - [toggleReaction] — локальный toggle (добавление/снятие) без сервера.
 */
class ChatReactionsUnitTest {

    @Test
    fun quickReactions_containsExpectedEmojis() {
        assertEquals(6, QUICK_REACTIONS.size)
        assertTrue(QUICK_REACTIONS.contains("❤️"))
        assertTrue(QUICK_REACTIONS.contains("👍"))
        assertTrue(QUICK_REACTIONS.contains("😂"))
        assertTrue(QUICK_REACTIONS.contains("😮"))
        assertTrue(QUICK_REACTIONS.contains("😢"))
        assertTrue(QUICK_REACTIONS.contains("🔥"))
    }

    @Test
    fun reactedBy_trueOnlyForOwnId() {
        val reaction = MessageReaction("👍", 2, listOf("u1", "u2"))
        assertTrue(reaction.reactedBy("u1"))
        assertTrue(reaction.reactedBy("u2"))
        assertFalse(reaction.reactedBy("u3"))
        assertFalse(reaction.reactedBy(null))
    }

    @Test
    fun toggle_addsNewReaction() {
        val out = emptyList<MessageReaction>().toggleReaction("👍", "me")
        assertEquals(1, out.size)
        assertEquals("👍", out[0].emoji)
        assertEquals(1, out[0].count)
        assertTrue(out[0].reactedBy("me"))
    }

    @Test
    fun toggle_joinsExistingReactionOfOthers() {
        val base = listOf(MessageReaction("👍", 1, listOf("other")))
        val out = base.toggleReaction("👍", "me")
        assertEquals(1, out.size)
        assertEquals(2, out[0].count)
        assertTrue(out[0].reactedBy("me"))
        assertTrue(out[0].reactedBy("other"))
    }

    @Test
    fun toggle_removesMineButKeepsOthers() {
        val base = listOf(MessageReaction("👍", 2, listOf("me", "other")))
        val out = base.toggleReaction("👍", "me")
        assertEquals(1, out.size)
        assertEquals(1, out[0].count)
        assertFalse(out[0].reactedBy("me"))
        assertTrue(out[0].reactedBy("other"))
    }

    @Test
    fun toggle_removesReactionEntirelyWhenLast() {
        val base = listOf(MessageReaction("👍", 1, listOf("me")))
        val out = base.toggleReaction("👍", "me")
        assertTrue(out.isEmpty())
    }

    @Test
    fun toggle_onlyAffectsTargetEmoji() {
        val base = listOf(
            MessageReaction("👍", 1, listOf("me")),
            MessageReaction("🔥", 1, listOf("me"))
        )
        val out = base.toggleReaction("👍", "me")
        assertEquals(1, out.size)
        assertEquals("🔥", out[0].emoji)
        assertTrue(out[0].reactedBy("me"))
    }
}
