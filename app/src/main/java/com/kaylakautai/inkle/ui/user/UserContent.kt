package com.kaylakautai.inkle.ui.user

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.BuildConfig
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.DebugFlag
import com.kaylakautai.inkle.model.DEFAULT_READING_GOAL
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.ui.components.InkleDropdownMenu
import com.kaylakautai.inkle.ui.components.InkleMenuItem
import com.kaylakautai.inkle.ui.model.Avatar
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.Muted
import com.kaylakautai.inkle.ui.theme.OnInk

/**
 * The Profile screen: who the user is, any email verification card, their reading stats and
 * the account actions. Each part lives in its own file in this package.
 */
@Composable
fun UserContent(
    modifier: Modifier = Modifier,
    userDisplayName: String,
    userBio: String,
    year: Int,
    userAvatar: Avatar? = null,
    books: List<MBook> = emptyList(),
    sessions: List<MSession> = emptyList(),
    booksFailed: Boolean = false,
    booksLoaded: Boolean = true,
    onRetryBooks: () -> Unit = {},
    readingGoal: Int = DEFAULT_READING_GOAL,
    reward: String? = null,
    onSaveGoalAndReward: (goal: Int, reward: String) -> Unit = { _, _ -> },
    onUpdateClick: () -> Unit,
    onRecapClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onResetDebugFlag: (DebugFlag?) -> Unit = {},
    onLogoutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit = {},
    unverifiedEmail: String? = null,
    verificationResent: Boolean = false,
    onResendVerification: () -> Unit = {},
    onDismissVerification: () -> Unit = {},
    emailJustVerified: Boolean = false,
    onEmailVerifiedShown: () -> Unit = {}
) {
    val pagePadding = AppTheme.spacing.mdSpacing
    val name = userDisplayName.asProfileText()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ProfileHeader(
            name = name,
            bio = userBio.asProfileText(),
            avatar = userAvatar,
            onEditClick = onUpdateClick,
            modifier = Modifier.padding(horizontal = pagePadding)
        )
        EmailVerificationCard(
            card = when {
                emailJustVerified -> VerifyCard.Verified
                unverifiedEmail != null -> VerifyCard.Pending(unverifiedEmail)
                else -> null
            },
            resent = verificationResent,
            onResend = onResendVerification,
            onDismiss = onDismissVerification,
            onVerifiedShown = onEmailVerifiedShown,
            modifier = Modifier.padding(horizontal = pagePadding)
        )
        if (booksFailed) {
            // Instead of the stamp card and stats, which would wrongly show zero books.
            BooksErrorCard(
                onRetry = onRetryBooks,
                modifier = Modifier.padding(horizontal = pagePadding)
            )
        } else {
            StampAndRewardCard(
                books = books,
                goal = readingGoal,
                reward = reward,
                year = year,
                ready = booksLoaded,
                onSave = onSaveGoalAndReward,
                modifier = Modifier.padding(horizontal = pagePadding)
            )
            ReadingSummary(
                books = books,
                sessions = sessions,
                onRecapClick = onRecapClick,
                modifier = Modifier.padding(horizontal = pagePadding)
            )
        }
        SettingsRow(
            onClick = onSettingsClick,
            modifier = Modifier.padding(horizontal = pagePadding)
        )
        AccountActions(
            onLogoutClick = onLogoutClick,
            onDeleteAccountClick = onDeleteAccountClick,
            onResetDebugFlag = onResetDebugFlag,
            modifier = Modifier
                .padding(horizontal = pagePadding)
                .padding(top = 24.dp)
        )
    }
}

/** A row that opens the app's settings. */
@Composable
private fun SettingsRow(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(ProfileCardShape)
            .background(CardBackground)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = Icons.Outlined.Settings, contentDescription = null, tint = Ink)
        Text(
            text = stringResource(R.string.profile_settings),
            color = Ink,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp)
        )
        Icon(imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Muted)
    }
}

/** Log out, delete account, and the app version. */
@Composable
private fun AccountActions(
    onLogoutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
    onResetDebugFlag: (DebugFlag?) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.profile_logout),
            color = OnInk,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(Ink)
                .clickable(onClick = onLogoutClick)
                .padding(horizontal = 20.dp, vertical = 14.dp)
        )
        Text(
            text = stringResource(R.string.profile_delete_account),
            color = Muted,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onDeleteAccountClick)
                .padding(horizontal = 20.dp, vertical = 10.dp)
        )
        VersionText(onResetDebugFlag = onResetDebugFlag)
    }
}

/**
 * The app version. In debug builds a long-press opens the developer menu, to forget what the app
 * remembers having shown (one flag, or all of them) and retest first-time experiences.
 */
@Composable
private fun VersionText(onResetDebugFlag: (DebugFlag?) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Text(
            text = stringResource(R.string.profile_version, BuildConfig.VERSION_NAME),
            color = Muted,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = if (BuildConfig.DEBUG) {
                Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { menuOpen = true }) }
            } else {
                Modifier
            }
        )
        if (BuildConfig.DEBUG) {
            InkleDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DebugFlag.entries.forEach { flag ->
                    InkleMenuItem(
                        text = stringResource(flag.label),
                        onClick = {
                            menuOpen = false
                            onResetDebugFlag(flag)
                        }
                    )
                }
                InkleMenuItem(
                    text = stringResource(R.string.debug_reset_all),
                    onClick = {
                        menuOpen = false
                        onResetDebugFlag(null)
                    }
                )
            }
        }
    }
}

/** Blank, or the literal "null" some older profiles stored, counts as not set. */
private fun String.asProfileText(): String? {
    val value = trim()
    return value.takeUnless { it.isEmpty() || it.equals("null", ignoreCase = true) }
}
