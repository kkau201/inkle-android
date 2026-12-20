package com.kaylakautai.inkle.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.ui.components.InkleDropdownMenu
import com.kaylakautai.inkle.ui.components.InkleTextField
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Cover
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.Muted
import com.kaylakautai.inkle.ui.theme.OnInk

/** The All / Want to read / Reading / Finished (and Did not finish, when any) chips above the shelf. */
@Composable
internal fun HomeFilters(
    selected: ShelfFilter,
    onSelect: (ShelfFilter) -> Unit,
    showDidNotFinish: Boolean = false,
    modifier: Modifier = Modifier
) {
    val filters = if (showDidNotFinish) {
        ShelfFilter.entries
    } else {
        ShelfFilter.entries.filterNot { it == ShelfFilter.DidNotFinish }
    }
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = AppTheme.spacing.mdSpacing),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        filters.forEach { filter ->
            val isSelected = filter == selected
            Text(
                text = filter.label(),
                color = if (isSelected) OnInk else Ink,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isSelected) Ink else CardBackground)
                    .clickable { onSelect(filter) }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

/** Secondary pills shown under Finished: top rated (4★+) and a Year dropdown. */
@Composable
internal fun FinishedSubFilters(
    years: List<Int>,
    selectedYear: Int?,
    onSelectYear: (Int?) -> Unit,
    showTopRated: Boolean,
    topRatedOnly: Boolean,
    onToggleTopRated: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = AppTheme.spacing.mdSpacing),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showTopRated) {
            SubFilterChip(
                text = stringResource(R.string.home_filter_top_rated),
                selected = topRatedOnly,
                onClick = onToggleTopRated
            )
        }
        if (years.size >= 2) {
            YearFilterMenu(
                years = years,
                selectedYear = selectedYear,
                onSelectYear = onSelectYear
            )
        }
    }
}

@Composable
private fun YearFilterMenu(
    years: List<Int>,
    selectedYear: Int?,
    onSelectYear: (Int?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = selectedYear != null
    val contentColor = if (selected) OnInk else Muted
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .clip(CircleShape)
                .background(if (selected) Ink else CardBackground)
                .then(
                    if (selected) Modifier else Modifier.border(1.dp, Cover, CircleShape)
                )
                .clickable { expanded = true }
                .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
        ) {
            Text(
                text = selectedYear?.toString() ?: stringResource(R.string.home_filter_year),
                color = contentColor,
                style = MaterialTheme.typography.labelMedium
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
        }
        InkleDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 320.dp)
        ) {
            YearMenuItem(
                text = stringResource(R.string.home_filter_all_years),
                selected = selectedYear == null,
                onClick = {
                    expanded = false
                    onSelectYear(null)
                }
            )
            years.forEach { year ->
                YearMenuItem(
                    text = year.toString(),
                    selected = selectedYear == year,
                    onClick = {
                        expanded = false
                        onSelectYear(year)
                    }
                )
            }
        }
    }
}

@Composable
private fun YearMenuItem(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Text(
                text = text,
                color = Ink,
                style = MaterialTheme.typography.bodyLarge
            )
        },
        trailingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Ink,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            null
        },
        onClick = onClick
    )
}

@Composable
private fun SubFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Text(
        text = text,
        color = if (selected) OnInk else Muted,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Ink else CardBackground)
            .then(
                if (selected) Modifier else Modifier.border(1.dp, Cover, CircleShape)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )
}

/** Pill search bar to filter books already on the user's shelf by title or author. */
@Composable
internal fun ShelfSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    InkleTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = stringResource(R.string.home_search_hint),
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = Muted
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.home_search_clear),
                        tint = Muted
                    )
                }
            }
        } else {
            null
        },
        shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
    )
}

/** Compact sort button + dropdown menu sitting across from the shelf heading. */
@Composable
internal fun ShelfSortMenu(
    selected: ShelfSort,
    onSelect: (ShelfSort) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val active = selected != ShelfSort.Default
    val tint = if (active) Ink else Muted
    Box(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(CircleShape)
                .clickable { expanded = true }
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SwapVert,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (active) selected.label() else stringResource(R.string.home_sort),
                color = tint,
                style = MaterialTheme.typography.labelLarge
            )
        }
        InkleDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            ShelfSort.entries.forEach { option ->
                val isSelected = option == selected
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option.label(),
                            color = Ink,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Ink,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    }
                )
            }
        }
    }
}

@Composable
private fun ShelfFilter.label(): String = when (this) {
    ShelfFilter.All -> stringResource(R.string.home_filter_all)
    ShelfFilter.WantToRead -> stringResource(R.string.home_filter_want_to_read)
    ShelfFilter.Reading -> stringResource(R.string.home_filter_reading)
    ShelfFilter.Finished -> stringResource(R.string.home_filter_finished)
    ShelfFilter.DidNotFinish -> stringResource(R.string.home_filter_dnf)
}

@Composable
private fun ShelfSort.label(): String = when (this) {
    ShelfSort.Default -> stringResource(R.string.home_sort_default)
    ShelfSort.RecentlyRead -> stringResource(R.string.home_sort_recent)
    ShelfSort.Title -> stringResource(R.string.home_sort_title)
    ShelfSort.Author -> stringResource(R.string.home_sort_author)
    ShelfSort.HighestRated -> stringResource(R.string.home_sort_rating)
    ShelfSort.Shortest -> stringResource(R.string.home_sort_shortest)
    ShelfSort.Longest -> stringResource(R.string.home_sort_longest)
}

/** The heading over the shelf: "Your shelf", or the filter's name. */
@Composable
internal fun shelfTitle(filter: ShelfFilter): String = when (filter) {
    ShelfFilter.All -> stringResource(R.string.home_shelf)
    else -> filter.label()
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Composable
private fun FinishedFiltersPreview() {
    AppTheme {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ShelfSearchBar(
                query = "Austen",
                onQueryChange = {},
                modifier = Modifier.padding(horizontal = AppTheme.spacing.mdSpacing)
            )
            HomeFilters(
                selected = ShelfFilter.Finished,
                onSelect = {}
            )
            FinishedSubFilters(
                years = listOf(2026, 2025, 2024),
                selectedYear = 2026,
                onSelectYear = {},
                showTopRated = true,
                topRatedOnly = true,
                onToggleTopRated = {}
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppTheme.spacing.mdSpacing),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.home_filter_finished),
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.titleLarge
                )
                ShelfSortMenu(
                    selected = ShelfSort.HighestRated,
                    onSelect = {}
                )
            }
        }
    }
}
