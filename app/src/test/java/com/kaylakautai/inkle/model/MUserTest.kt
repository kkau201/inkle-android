package com.kaylakautai.inkle.model

import com.kaylakautai.inkle.ui.model.Avatar
import org.junit.Assert.assertEquals
import org.junit.Test

class MUserTest {

    @Test
    fun readingGoal_missing_isTheDefault() {
        assertEquals(DEFAULT_READING_GOAL, (null as Int?).asReadingGoal())
    }

    @Test
    fun readingGoal_isClampedToTheAllowedRange() {
        assertEquals(MIN_READING_GOAL, 0.asReadingGoal())
        assertEquals(MAX_READING_GOAL, 30.asReadingGoal())
        assertEquals(10, 10.asReadingGoal())
    }

    @Test
    fun toMap_writesTheProfile_withTheGoalClamped() {
        val user = MUser(userId = "uid-1", displayName = "Jane", avatarUrl = "avatar_2", quote = "Read", readingGoal = 50)

        assertEquals(
            mapOf(
                USER_ID to "uid-1",
                DISPLAY_NAME to "Jane",
                AVATAR_URL to "avatar_2",
                QUOTE to "Read",
                READING_GOAL to MAX_READING_GOAL
            ),
            user.toMap()
        )
    }

    @Test
    fun avatar_knownId_isThatAvatar() {
        assertEquals(Avatar.AVATAR_3, MUser(userId = "u", displayName = "J", avatarUrl = Avatar.AVATAR_3.id).avatar)
    }

    @Test
    fun avatar_unknownOrBlankId_fallsBackToTheFirst() {
        assertEquals(Avatar.AVATAR_1, MUser(userId = "u", displayName = "J", avatarUrl = "no-such").avatar)
        assertEquals(Avatar.AVATAR_1, MUser(userId = "u", displayName = "J").avatar)
    }
}
