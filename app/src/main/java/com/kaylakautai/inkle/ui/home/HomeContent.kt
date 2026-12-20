package com.kaylakautai.inkle.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.google.firebase.Timestamp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.ui.theme.AppTheme

/**
 * The Home screen: a greeting, shelf filters, and the books on the shelf. Each part lives in
 * its own file in this package.
 */
@Composable
fun HomeContent(
    padding: PaddingValues,
    displayName: String?,
    readingList: List<MBook>,
    onBookClick: (String) -> Unit,
    recapPromptYear: Int? = null,
    onRecapPromptClick: () -> Unit = {},
    onRecapPromptDismiss: () -> Unit = {}
) {
    var filterName by rememberSaveable { mutableStateOf(ShelfFilter.All.name) }
    var sortName by rememberSaveable { mutableStateOf(ShelfSort.RecentlyRead.name) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedYear by rememberSaveable { mutableStateOf<Int?>(null) }
    var topRatedOnly by rememberSaveable { mutableStateOf(false) }

    val rawFilter = ShelfFilter.valueOf(filterName)
    val sort = ShelfSort.valueOf(sortName)
    val years = remember(readingList) { finishedYears(readingList) }
    val showTopRated = remember(readingList) { hasTopRatedFinished(readingList) }
    val showDidNotFinish = remember(readingList) { hasDidNotFinish(readingList) }
    val filter = if (rawFilter == ShelfFilter.DidNotFinish && !showDidNotFinish) {
        ShelfFilter.All
    } else {
        rawFilter
    }
    val effectiveYear = selectedYear?.takeIf { it in years }
    val effectiveTopRated = topRatedOnly && showTopRated

    BackHandler(enabled = searchOpen) {
        searchQuery = ""
        searchOpen = false
    }

    val shelf = remember(readingList, filter, sort, searchQuery, effectiveYear, effectiveTopRated) {
        filterAndSortShelf(
            books = readingList,
            filter = filter,
            sort = sort,
            query = searchQuery,
            finishedYear = effectiveYear,
            topRatedOnly = effectiveTopRated
        )
    }
    val hasFinishedSubFilters = filter == ShelfFilter.Finished && (years.size >= 2 || showTopRated)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(top = 24.dp, bottom = 20.dp)
    ) {
        HomeHeader(
            displayName = displayName,
            bookCount = readingList.size,
            showSearchAction = readingList.isNotEmpty(),
            searchOpen = searchOpen,
            onSearchToggle = {
                if (searchOpen) {
                    searchQuery = ""
                    searchOpen = false
                } else {
                    searchOpen = true
                }
            }
        )
        AnimatedVisibility(visible = searchOpen && readingList.isNotEmpty()) {
            ShelfSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                modifier = Modifier
                    .padding(horizontal = AppTheme.spacing.mdSpacing)
                    .padding(top = 16.dp)
            )
        }
        recapPromptYear?.let { year ->
            RecapPromptCard(
                year = year,
                onClick = onRecapPromptClick,
                onDismiss = onRecapPromptDismiss,
                modifier = Modifier
                    .padding(horizontal = AppTheme.spacing.mdSpacing)
                    .padding(top = 20.dp)
            )
        }
        HomeFilters(
            selected = filter,
            onSelect = { next ->
                filterName = next.name
                if (next != ShelfFilter.Finished) {
                    selectedYear = null
                    topRatedOnly = false
                }
            },
            showDidNotFinish = showDidNotFinish,
            modifier = Modifier.padding(top = 22.dp)
        )
        AnimatedVisibility(visible = hasFinishedSubFilters) {
            FinishedSubFilters(
                years = years,
                selectedYear = effectiveYear,
                onSelectYear = { selectedYear = it },
                showTopRated = showTopRated,
                topRatedOnly = effectiveTopRated,
                onToggleTopRated = { topRatedOnly = !effectiveTopRated },
                modifier = Modifier.padding(top = 10.dp)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppTheme.spacing.mdSpacing,
                    end = AppTheme.spacing.smSpacing,
                    top = 28.dp,
                    bottom = 16.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            HomeSectionTitle(
                title = if (searchQuery.isNotBlank()) {
                    pluralStringResource(R.plurals.home_search_matches, shelf.size, shelf.size)
                } else {
                    shelfTitle(filter)
                }
            )
            if (readingList.size >= 2) {
                ShelfSortMenu(
                    selected = sort,
                    onSelect = { sortName = it.name }
                )
            }
        }
        if (shelf.isEmpty()) {
            EmptyShelf(
                title = if (readingList.isEmpty()) stringResource(R.string.home_empty_title) else null,
                body = stringResource(
                    when {
                        readingList.isEmpty() -> R.string.home_empty_body
                        searchQuery.isNotBlank() -> R.string.home_search_empty
                        else -> R.string.home_filter_empty
                    }
                )
            )
        } else {
            ShelfRow(
                books = shelf,
                onBookClick = onBookClick
            )
        }
    }
}

@Composable
private fun HomeSectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.titleLarge,
        modifier = modifier
    )
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF, heightDp = 960)
@Composable
private fun HomeContentPreview() {
    val started = Timestamp(1_735_689_600, 0)
    val finished = Timestamp(1_740_000_000, 0)
    val books = listOf(
        MBook(id = "1", title = "Pride and Prejudice", authors = listOf("Jane Austen"), startedReading = started),
        MBook(id = "2", title = "Piranesi", authors = listOf("Susanna Clarke"), startedReading = started, finishedReading = finished, finishedOn = "2026", rating = 5.0),
        MBook(id = "3", title = "The Left Hand of Darkness", authors = listOf("Ursula K. Le Guin"), startedReading = started, finishedReading = finished, finishedOn = "2025", rating = 4.0),
        MBook(id = "4", title = "Dune", authors = listOf("Frank Herbert")),
        MBook(id = "5", title = "Circe", authors = listOf("Madeline Miller")),
        MBook(id = "6", title = "A Wizard of Earthsea", authors = listOf("Ursula K. Le Guin")),
        MBook(id = "7", title = "Rebecca", authors = listOf("Daphne du Maurier")),
        MBook(id = "8", title = "Pachinko", authors = listOf("Min Jin Lee")),
        MBook(id = "9", title = "Frankenstein", authors = listOf("Mary Shelley")),
        MBook(id = "10", title = "Emma", authors = listOf("Jane Austen")),
        MBook(id = "11", title = "Jane Eyre", authors = listOf("Charlotte Brontë")),
        MBook(id = "12", title = "The Secret History", authors = listOf("Donna Tartt"), startedReading = started, finishedReading = finished, finishedOn = "2025", rating = 5.0),
        MBook(id = "13", title = "Normal People", authors = listOf("Sally Rooney")),
        MBook(id = "14", title = "Beloved", authors = listOf("Toni Morrison")),
        MBook(id = "15", title = "Small Things Like These", authors = listOf("Claire Keegan"))
    )
    AppTheme {
        HomeContent(
            padding = PaddingValues(0.dp),
            displayName = "Jane",
            readingList = books,
            onBookClick = {}
        )
    }
}
