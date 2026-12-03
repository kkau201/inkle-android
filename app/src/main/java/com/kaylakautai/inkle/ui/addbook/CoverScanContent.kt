package com.kaylakautai.inkle.ui.addbook

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.ui.components.InkleButton
import com.kaylakautai.inkle.ui.components.InkleDropdownMenu
import com.kaylakautai.inkle.ui.components.InkleFieldLabel
import com.kaylakautai.inkle.ui.components.InkleMenuItem
import com.kaylakautai.inkle.ui.components.InkleOutlinedButton
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Cover
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.Muted

/*
 * What the add-a-book form shows after a cover scan: the books Google Books found for it (and a
 * preview of each), and the lines read off the cover to fix a wrong guess with.
 */

/** The heading over the form after a cover scan, with the reminder to check what was read. */
@Composable
internal fun ScannedFormHeading(title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            color = Ink,
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = stringResource(R.string.add_book_check_hint),
            color = Muted,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

/** Books Google Books found for the cover: tapping one previews it, and has the real details. */
@Composable
internal fun CoverMatchList(
    matches: List<CoverMatch>,
    finding: Boolean,
    onMatchClick: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.add_book_matches_title),
            color = Ink,
            style = MaterialTheme.typography.titleMedium
        )
        if (finding) {
            Text(
                text = stringResource(R.string.add_book_matches_loading),
                color = Muted,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        matches.forEach { match ->
            CoverMatchCard(match = match, onClick = { onMatchClick(match.bookId) })
        }
        if (matches.isNotEmpty()) {
            Text(
                text = stringResource(R.string.add_book_matches_none),
                color = Muted,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun CoverMatchCard(match: CoverMatch, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(CardBackground)
            .border(1.dp, Cover, MaterialTheme.shapes.medium)
            .clickable(
                role = Role.Button,
                // Read aloud as "Preview Dune" instead of just "double tap to activate".
                onClickLabel = stringResource(R.string.add_book_match_preview_action, match.title),
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = match.title,
            color = Ink,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (match.onShelf) {
            OnShelfLabel()
        }
        if (match.authors.isNotEmpty()) {
            Text(
                text = match.authors,
                color = Muted,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OnShelfLabel() {
    Text(
        text = stringResource(R.string.add_book_match_on_shelf),
        color = Ink,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold
    )
}

/**
 * A look at a match without leaving the form: its cover, details and description. "Add to
 * shelf" asks for a status and saves it (or "View on shelf" opens a book already there);
 * "Not this one" just closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MatchPreview(
    match: CoverMatch,
    saving: Boolean,
    onAdd: () -> Unit,
    onOpen: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // No half-open state: it opens as tall as its (capped) content, so the buttons at the
        // bottom are on screen instead of below the fold.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                // Keep the buttons clear of the system navigation bar.
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            // The details scroll within a capped height, so the sheet stays compact however long
            // the description is, and the buttons below are always in view.
            MatchPreviewDetails(
                match = match,
                modifier = Modifier
                    .heightIn(max = PREVIEW_DETAILS_MAX_HEIGHT)
                    .verticalScroll(rememberScrollState())
            )
            // A clear either/or at the bottom: not this one, or add it.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InkleOutlinedButton(
                    text = stringResource(R.string.add_book_preview_dismiss),
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                if (match.onShelf) {
                    InkleButton(
                        text = stringResource(R.string.add_book_preview_view),
                        onClick = onOpen,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    InkleButton(
                        text = stringResource(R.string.add_book_preview_add),
                        enabled = !saving,
                        onClick = onAdd,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private val PREVIEW_DETAILS_MAX_HEIGHT = 300.dp

@Composable
private fun MatchPreviewDetails(match: CoverMatch, modifier: Modifier = Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                modifier = Modifier
                    .width(84.dp)
                    .height(126.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(Cover)
            ) {
                match.imageUrl?.let { url ->
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current).data(url).build(),
                        contentDescription = stringResource(R.string.cont_desc_book_image),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = match.title,
                    color = Ink,
                    style = MaterialTheme.typography.titleLarge
                )
                if (match.authors.isNotEmpty()) {
                    Text(
                        text = match.authors,
                        color = Muted,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                match.pageCount?.let {
                    Text(
                        text = pluralStringResource(R.plurals.add_book_preview_pages, it, it),
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (match.onShelf) {
                    OnShelfLabel()
                }
            }
        }
        match.description?.let {
            Text(
                text = it,
                color = Ink,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/** What was read off the cover: tap a line to use it as the title or add it as an author. */
@Composable
internal fun CoverLines(
    lines: List<String>,
    onUseAsTitle: (String) -> Unit,
    onUseAsAuthor: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        InkleFieldLabel(stringResource(R.string.add_book_cover_lines_title))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            lines.forEach { line ->
                CoverLinePill(line = line, onUseAsTitle = onUseAsTitle, onUseAsAuthor = onUseAsAuthor)
            }
        }
    }
}

@Composable
private fun CoverLinePill(
    line: String,
    onUseAsTitle: (String) -> Unit,
    onUseAsAuthor: (String) -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Text(
            text = line,
            color = Ink,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 280.dp)
                .clip(CircleShape)
                .background(CardBackground)
                .border(1.dp, Cover, CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.add_book_cover_line_action),
                    onClick = { menuOpen = true }
                )
                .padding(horizontal = 14.dp, vertical = 8.dp)
        )
        InkleDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            InkleMenuItem(
                text = stringResource(R.string.add_book_use_as_title),
                onClick = {
                    menuOpen = false
                    onUseAsTitle(line)
                }
            )
            InkleMenuItem(
                text = stringResource(R.string.add_book_use_as_author),
                onClick = {
                    menuOpen = false
                    onUseAsAuthor(line)
                }
            )
        }
    }
}
