package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.CanonicalBibleCatalog
import com.example.domain.ReadingPlanEngine
import com.example.domain.ReadingPlanGroup
import com.example.domain.ReadingPlanType
import com.example.ui.theme.AppIcons

private val QUICK_DAILY_GOALS = listOf(1, 2, 3, 5, 10)

@Composable
fun DailyGoalStepper(
    dailyGoal: Int,
    onGoalChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.plan_daily_chapters_range),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalIconButton(
                    onClick = {
                        onGoalChange((dailyGoal - 1).coerceAtLeast(ReadingPlanEngine.MIN_DAILY_CHAPTERS))
                    },
                    enabled = dailyGoal > ReadingPlanEngine.MIN_DAILY_CHAPTERS,
                    modifier = Modifier.testTag("plan_goal_minus_button"),
                ) {
                    Text(
                        text = "−",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = dailyGoal.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .testTag("plan_goal_value"),
                )
                FilledTonalIconButton(
                    onClick = {
                        onGoalChange((dailyGoal + 1).coerceAtMost(ReadingPlanEngine.MAX_DAILY_CHAPTERS))
                    },
                    enabled = dailyGoal < ReadingPlanEngine.MAX_DAILY_CHAPTERS,
                    modifier = Modifier.testTag("plan_goal_plus_button"),
                ) {
                    Text(
                        text = "+",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QUICK_DAILY_GOALS.forEach { goal ->
                FilterChip(
                    selected = dailyGoal == goal,
                    onClick = { onGoalChange(goal) },
                    label = { Text(stringResource(R.string.home_chapters_goal, goal)) },
                    modifier = Modifier.testTag("plan_goal_chip_$goal"),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingPlanPickerSheet(
    initialPlanType: ReadingPlanType,
    initialCustomBookCodes: List<String>,
    initialDailyGoal: Int,
    uiLanguage: String,
    onApply: (planType: ReadingPlanType, customBookCodes: List<String>, dailyGoal: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedPlan by remember(initialPlanType) { mutableStateOf(initialPlanType) }
    var dailyGoal by remember(initialDailyGoal) {
        mutableIntStateOf(
            initialDailyGoal.coerceIn(
                ReadingPlanEngine.MIN_DAILY_CHAPTERS,
                ReadingPlanEngine.MAX_DAILY_CHAPTERS,
            )
        )
    }
    var selectedSingleBook by remember(initialCustomBookCodes) {
        mutableStateOf(initialCustomBookCodes.firstOrNull { it in CanonicalBibleCatalog.byCode } ?: "JHN")
    }
    var selectedCustomBooks by remember(initialCustomBookCodes) {
        val valid = initialCustomBookCodes.filter { it in CanonicalBibleCatalog.byCode }.toSet()
        mutableStateOf(valid.ifEmpty { setOf("JHN") })
    }
    var bookSearch by remember { mutableStateOf("") }
    var testamentFilter by remember { mutableStateOf("ALL") }
    val listState = rememberLazyListState()

    val effectiveBooks = when (selectedPlan) {
        ReadingPlanType.BY_BOOK -> listOf(selectedSingleBook)
        ReadingPlanType.CUSTOM_BOOKS -> CanonicalBibleCatalog.books
            .filter { it.usfmCode in selectedCustomBooks }
            .map { it.usfmCode }
        else -> emptyList()
    }
    val totalChapters = remember(selectedPlan, effectiveBooks, selectedCustomBooks) {
        if (selectedPlan == ReadingPlanType.CUSTOM_BOOKS && selectedCustomBooks.isEmpty()) {
            0
        } else {
            ReadingPlanEngine.chaptersForPlan(selectedPlan, effectiveBooks).size
        }
    }
    val estimatedDays = remember(totalChapters, dailyGoal) {
        ReadingPlanEngine.estimateDays(totalChapters, dailyGoal)
    }
    val activePlanSummaryLabel = remember(selectedPlan, effectiveBooks, uiLanguage) {
        if (selectedPlan == ReadingPlanType.CUSTOM_BOOKS && selectedCustomBooks.isEmpty()) {
            selectedPlan.localizedTitle(uiLanguage)
        } else {
            ReadingPlanEngine.localizedPlanLabel(selectedPlan, effectiveBooks, uiLanguage)
        }
    }

    val filteredBooks = remember(bookSearch, testamentFilter, uiLanguage) {
        val query = bookSearch.trim().lowercase()
        CanonicalBibleCatalog.books.filter { book ->
            val matchesTestament = testamentFilter == "ALL" || book.testament == testamentFilter
            val matchesQuery = query.isEmpty() ||
                book.nameEn.lowercase().contains(query) ||
                book.nameAm.lowercase().contains(query) ||
                book.usfmCode.lowercase().contains(query)
            matchesTestament && matchesQuery
        }
    }

    val showBookPicker = selectedPlan == ReadingPlanType.BY_BOOK ||
        selectedPlan == ReadingPlanType.CUSTOM_BOOKS
    val canSave = !(selectedPlan == ReadingPlanType.CUSTOM_BOOKS && selectedCustomBooks.isEmpty())

    LaunchedEffect(selectedPlan) {
        if (selectedPlan == ReadingPlanType.BY_BOOK || selectedPlan == ReadingPlanType.CUSTOM_BOOKS) {
            val targetIdx = listState.layoutInfo.totalItemsCount - filteredBooks.size - 2
            if (targetIdx > 0) {
                listState.animateScrollToItem(targetIdx.coerceAtLeast(0))
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag("reading_plan_picker_sheet"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.plan_picker_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.plan_picker_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("plan_picker_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.verse_study_close),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Live plan summary banner
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = AppIcons.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activePlanSummaryLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(
                                R.string.plan_summary_format,
                                dailyGoal,
                                totalChapters,
                                estimatedDays,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            modifier = Modifier.testTag("plan_picker_summary"),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 460.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "daily_goal") {
                    DailyGoalStepper(
                        dailyGoal = dailyGoal,
                        onGoalChange = { dailyGoal = it },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }

                ReadingPlanGroup.entries.forEach { group ->
                    item(key = "group_${group.name}") {
                        Text(
                            text = group.localizedTitle(uiLanguage),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                        )
                    }
                    val groupPlans = ReadingPlanType.entries.filter { it.group == group }
                    items(groupPlans, key = { it.id }) { plan ->
                        val isSelected = selectedPlan == plan
                        val planBooksPreview = when (plan) {
                            ReadingPlanType.BY_BOOK -> listOf(selectedSingleBook)
                            ReadingPlanType.CUSTOM_BOOKS -> effectiveBooks
                            else -> emptyList()
                        }
                        val planTotal = remember(plan, planBooksPreview, selectedCustomBooks) {
                            if (plan == ReadingPlanType.CUSTOM_BOOKS && selectedCustomBooks.isEmpty()) {
                                0
                            } else {
                                ReadingPlanEngine.chaptersForPlan(plan, planBooksPreview).size
                            }
                        }
                        val planDays = ReadingPlanEngine.estimateDays(planTotal, dailyGoal)
                        PlanOptionCard(
                            title = plan.localizedTitle(uiLanguage),
                            description = plan.localizedDesc(uiLanguage),
                            meta = stringResource(R.string.plan_chapters_estimate, planTotal, planDays),
                            selected = isSelected,
                            onClick = { selectedPlan = plan },
                            modifier = Modifier.testTag("plan_sheet_option_${plan.id}"),
                        )
                    }
                }

                if (showBookPicker) {
                    item(key = "book_picker_header") {
                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(
                                        if (selectedPlan == ReadingPlanType.BY_BOOK) {
                                            R.string.plan_single_book_hint
                                        } else {
                                            R.string.plan_custom_books_hint
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                if (selectedPlan == ReadingPlanType.CUSTOM_BOOKS) {
                                    Text(
                                        text = stringResource(
                                            R.string.plan_selected_books_count,
                                            selectedCustomBooks.size,
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            AnimatedVisibility(visible = selectedPlan == ReadingPlanType.CUSTOM_BOOKS) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            selectedCustomBooks = selectedCustomBooks + ReadingPlanEngine.GOSPELS_CODES
                                        },
                                        label = { Text(stringResource(R.string.plan_quick_gospels)) },
                                        modifier = Modifier.testTag("plan_quick_gospels"),
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            selectedCustomBooks = selectedCustomBooks + ReadingPlanEngine.PAUL_LETTERS_CODES
                                        },
                                        label = { Text(stringResource(R.string.plan_quick_paul)) },
                                        modifier = Modifier.testTag("plan_quick_paul"),
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            selectedCustomBooks = selectedCustomBooks + ReadingPlanEngine.GENERAL_LETTERS_CODES
                                        },
                                        label = { Text(stringResource(R.string.plan_quick_general)) },
                                        modifier = Modifier.testTag("plan_quick_general"),
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            selectedCustomBooks = selectedCustomBooks +
                                                CanonicalBibleCatalog.books.filter { it.testament == "NT" }.map { it.usfmCode }
                                        },
                                        label = { Text(stringResource(R.string.plan_quick_nt)) },
                                        modifier = Modifier.testTag("plan_quick_nt"),
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            selectedCustomBooks = selectedCustomBooks + ReadingPlanEngine.PSALMS_PROVERBS_CODES
                                        },
                                        label = { Text(stringResource(R.string.plan_quick_psalms_proverbs)) },
                                        modifier = Modifier.testTag("plan_quick_psalms_proverbs"),
                                    )
                                    TextButton(
                                        onClick = { selectedCustomBooks = emptySet() },
                                        modifier = Modifier.testTag("plan_quick_clear"),
                                    ) {
                                        Text(stringResource(R.string.plan_quick_clear))
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = bookSearch,
                                onValueChange = { bookSearch = it },
                                placeholder = { Text(stringResource(R.string.plan_search_books_hint)) },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null)
                                },
                                trailingIcon = {
                                    if (bookSearch.isNotEmpty()) {
                                        IconButton(onClick = { bookSearch = "" }) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = stringResource(R.string.plan_quick_clear),
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("plan_book_search_input"),
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = testamentFilter == "ALL",
                                    onClick = { testamentFilter = "ALL" },
                                    label = { Text(stringResource(R.string.reader_books_all)) },
                                    modifier = Modifier.testTag("plan_filter_all"),
                                )
                                FilterChip(
                                    selected = testamentFilter == "OT",
                                    onClick = { testamentFilter = "OT" },
                                    label = { Text(stringResource(R.string.reader_books_ot)) },
                                    modifier = Modifier.testTag("plan_filter_ot"),
                                )
                                FilterChip(
                                    selected = testamentFilter == "NT",
                                    onClick = { testamentFilter = "NT" },
                                    label = { Text(stringResource(R.string.reader_books_nt)) },
                                    modifier = Modifier.testTag("plan_filter_nt"),
                                )
                            }
                        }
                    }

                    items(filteredBooks, key = { "book_${it.usfmCode}" }) { book ->
                        val isChecked = if (selectedPlan == ReadingPlanType.BY_BOOK) {
                            selectedSingleBook == book.usfmCode
                        } else {
                            book.usfmCode in selectedCustomBooks
                        }
                        val toggleAction = {
                            if (selectedPlan == ReadingPlanType.BY_BOOK) {
                                selectedSingleBook = book.usfmCode
                            } else {
                                selectedCustomBooks = if (isChecked) {
                                    selectedCustomBooks - book.usfmCode
                                } else {
                                    selectedCustomBooks + book.usfmCode
                                }
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = toggleAction)
                                .testTag("plan_book_row_${book.usfmCode}"),
                            color = if (isChecked) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (selectedPlan == ReadingPlanType.BY_BOOK) {
                                    RadioButton(selected = isChecked, onClick = toggleAction)
                                } else {
                                    Checkbox(checked = isChecked, onCheckedChange = { toggleAction() })
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = book.localizedName(uiLanguage),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                    if (uiLanguage == "am") {
                                        Text(
                                            text = book.nameEn,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.plan_book_chapters, book.chapterCount),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                if (!canSave) {
                    Text(
                        text = stringResource(R.string.plan_empty_selection_warning),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                Button(
                    onClick = {
                        onApply(selectedPlan, effectiveBooks, dailyGoal)
                        onDismiss()
                    },
                    enabled = canSave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("plan_picker_save_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.plan_save_apply))
                }
            }
        }
    }
}

@Composable
private fun PlanOptionCard(
    title: String,
    description: String,
    meta: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        },
        border = if (selected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
