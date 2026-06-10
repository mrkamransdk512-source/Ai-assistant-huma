package com.example.ui.screen

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.CustomToolEntity
import com.example.data.db.SavedSolutionEntity
import com.example.ui.viewmodel.CompanionViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorScreen(
    viewModel: CompanionViewModel,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var subTab by remember { mutableStateOf(0) } // 0 = Solver, 1 = Tool Maker / Apps

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // --- Tab Selection Headers ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0x1BFFFFFF), RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val tabs = listOf("Work & Problem Solver", "On-Demand Micro Apps")
            tabs.forEachIndexed { index, title ->
                val isSelected = subTab == index
                val itemBg = if (isSelected) Color(0xFFFF4081) else Color.Transparent
                val textCol = if (isSelected) Color.White else Color.Gray

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(itemBg)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            subTab = index
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = textCol,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        when (subTab) {
            0 -> UniversalSolverDeck(viewModel)
            1 -> CustomToolMakerDeck(viewModel)
        }
    }
}

// ==================== COGNITIVE SOLVER DECK ====================

@Composable
fun UniversalSolverDeck(viewModel: CompanionViewModel) {
    val haptic = LocalHapticFeedback.current
    val solvingState by viewModel.solvingState.collectAsState()
    val solvedGuide by viewModel.solvedGuide.collectAsState()
    val savedSolutions by viewModel.savedSolutions.collectAsState(initial = emptyList())

    var problemText by remember { mutableStateOf("") }
    var expandedSolutionId by remember { mutableStateOf<Int?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "AI Universal Consultant",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Describe any business loss, study block, calculations or daily tasks. Get detailed action plans instantly.",
                    fontSize = 11.sp,
                    color = Color.LightGray
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0x12FFFFFF)),
                border = BorderStroke(1.dp, Color(0x20FFFFFF)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Enter Your Problem or Goal:",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = problemText,
                        onValueChange = { problemText = it },
                        placeholder = { Text("Example: I want to optimize a diet recipe for a busy diabetic person...", color = Color.Gray) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .testTag("solver_input_field"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFFFF4081),
                            unfocusedBorderColor = Color(0x20FFFFFF)
                        ),
                        singleLine = false,
                        maxLines = 5
                    )

                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (problemText.isNotBlank()) {
                                viewModel.solveProblem(problemText)
                            }
                        },
                        enabled = solvingState != "LOADING" && problemText.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("run_solver_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6200EE))
                    ) {
                        if (solvingState == "LOADING") {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Star, contentDescription = "Solve")
                                Text("Compile Action Plan", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // --- Active Solved Guide Show ---
        if (solvingState == "SUCCESS" && solvedGuide != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0x2200FF66)),
                    border = BorderStroke(1.dp, Color(0xFF00FF66)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "✨ Solutions Created Ready!",
                                color = Color(0xFF00FF66),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            IconButton(onClick = { viewModel.deleteSolution(solvedGuide!!.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.LightGray)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = solvedGuide!!.solutionText,
                            color = Color.White,
                            fontSize = 13.sp,
                            modifier = Modifier.verticalScroll(rememberScrollState()).heightIn(max = 300.dp)
                        )
                    }
                }
            }
        }

        // --- Historically Saved Solutions ---
        item {
            Text(
                text = "Solution Log History (${savedSolutions.size})",
                fontSize = 15.sp,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (savedSolutions.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No plans created yet. Ask above to start solving life or business plans dhyan se!", color = Color.Gray, fontSize = 12.sp, textAlign = TextAlign.Center)
                }
            }
        } else {
            items(savedSolutions) { item ->
                val isExpanded = expandedSolutionId == item.id
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0x0EFFFFFF)),
                    border = BorderStroke(1.dp, if (isExpanded) Color(0xFFFF4081) else Color(0x15FFFFFF)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            expandedSolutionId = if (isExpanded) null else item.id
                        }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = item.problem,
                                    color = Color.Gray,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                            Row {
                                IconButton(onClick = { viewModel.deleteSolution(item.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red, modifier = Modifier.size(18.dp))
                                }
                                Icon(
                                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Expand",
                                    tint = Color.LightGray
                                )
                            }
                        }

                        if (isExpanded) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Divider(color = Color(0x20FFFFFF))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = item.solutionText,
                                color = Color.LightGray,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

// ==================== ON-DEMAND APP GENERATOR DECK ====================

data class CustomToolInput(
    val id: String,
    val label: String,
    val isNumber: Boolean,
    val placeholder: String
)

fun parseCustomToolInputs(raw: String): List<CustomToolInput> {
    if (raw.isBlank()) return emptyList()
    val cleanRaw = raw.replace("FIELDS:", "").trim()
    return cleanRaw.split(";").mapNotNull { item ->
        val parts = item.split("|")
        if (parts.size >= 4) {
            CustomToolInput(
                id = parts[0].trim(),
                label = parts[1].trim(),
                isNumber = parts[2].trim().uppercase() == "NUMBER",
                placeholder = parts[3].trim()
            )
        } else null
    }
}

@Composable
fun CustomToolMakerDeck(viewModel: CompanionViewModel) {
    val haptic = LocalHapticFeedback.current
    val toolCreationState by viewModel.toolCreationState.collectAsState()
    val customTools by viewModel.customTools.collectAsState(initial = emptyList())
    val selectedToolResult by viewModel.selectedToolResult.collectAsState()
    val toolRunningState by viewModel.toolRunningState.collectAsState()

    var requestText by remember { mutableStateOf("") }
    var activeRunningTool by remember { mutableStateOf<CustomToolEntity?>(null) }
    val dynamicInputsState = remember { mutableStateMapOf<String, String>() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Dynamic On-Demand App Builder",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Tell Huma what app, utility or calculator you want to make. Huma compiles configuration layout immediately!",
                    fontSize = 11.sp,
                    color = Color.LightGray
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0x12FFFFFF)),
                border = BorderStroke(1.dp, Color(0x20FFFFFF)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "What kind of app tools do you want to build?",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = requestText,
                        onValueChange = { requestText = it },
                        placeholder = { Text("Example: Loan interest rates calculator, Daily water logs tracking...", color = Color.Gray) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp)
                            .testTag("app_builder_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFFFF4081),
                            unfocusedBorderColor = Color(0x20FFFFFF)
                        ),
                        singleLine = false,
                        maxLines = 3
                    )

                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (requestText.isNotBlank()) {
                                viewModel.makeCustomTool(requestText)
                            }
                        },
                        enabled = toolCreationState != "LOADING" && requestText.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("submit_app_builder_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6200EE))
                    ) {
                        if (toolCreationState == "LOADING") {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Build, contentDescription = "Build")
                                Text("Assemble Dynamic App Form", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // --- Active Micro-App Render Playground ---
        if (activeRunningTool != null) {
            item {
                val tool = activeRunningTool!!
                val inputs = remember(tool.id) { parseCustomToolInputs(tool.inputsJson) }

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0x1BFFFFFF)),
                    border = BorderStroke(1.dp, Color(0xFFFF4081)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "⚡ Mini App: ${tool.name}",
                                    color = Color(0xFFFF4081),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                                Text(
                                    text = tool.description,
                                    color = Color.LightGray,
                                    fontSize = 11.sp
                                )
                            }
                            IconButton(onClick = { activeRunningTool = null }) {
                                Icon(Icons.Default.Close, contentDescription = "Close Player", tint = Color.White)
                            }
                        }

                        Divider(color = Color(0x20FFFFFF))

                        // Dynamic Custom Inputs Form fields generator
                        inputs.forEach { input ->
                            var fieldValue by remember(input.id) {
                                mutableStateOf(dynamicInputsState[input.id] ?: "")
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(text = input.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                OutlinedTextField(
                                    value = fieldValue,
                                    onValueChange = {
                                        fieldValue = it
                                        dynamicInputsState[input.id] = it
                                    },
                                    placeholder = { Text(input.placeholder, color = Color.Gray) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = Color(0xFFFF4081),
                                        unfocusedBorderColor = Color(0x30FFFFFF)
                                    ),
                                    keyboardOptions = if (input.isNumber) {
                                        KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                                    } else KeyboardOptions.Default
                                )
                            }
                        }

                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.runCustomTool(tool, dynamicInputsState.toMap())
                            },
                            enabled = toolRunningState != "RUNNING",
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00FF66))
                        ) {
                            if (toolRunningState == "RUNNING") {
                                CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(24.dp))
                            } else {
                                Text("Process Dynamic Answers", color = Color.Black, fontWeight = FontWeight.Black)
                            }
                        }

                        if (!selectedToolResult.isNullOrBlank()) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0x20050510)),
                                border = BorderStroke(1.dp, Color(0x50FFFFFF)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Compiled Solutions Outcomes:", color = Color(0xFFFF85A1), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(selectedToolResult!!, color = Color.White, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- Custom Accumulated Dynamic Apps Store ---
        item {
            Text(
                text = "My Built AI Applications (${customTools.size})",
                fontSize = 15.sp,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (customTools.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No devices/apps assembled yet. Write what utility you wanna generate dost!", color = Color.Gray, fontSize = 12.sp, textAlign = TextAlign.Center)
                }
            }
        } else {
            items(customTools) { tool ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0x0EFFFFFF)),
                    border = BorderStroke(1.dp, Color(0x15FFFFFF)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            activeRunningTool = tool
                            dynamicInputsState.clear()
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Play tag", tint = Color(0xFF00FF66), modifier = Modifier.size(16.dp))
                                Text(
                                    text = tool.name,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                            Text(
                                text = tool.description,
                                color = Color.LightGray,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .background(Color(0x306200EE), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(text = tool.category, color = Color(0xFFBB86FC), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = {
                                if (activeRunningTool?.id == tool.id) {
                                    activeRunningTool = null
                                }
                                viewModel.deleteTool(tool.id)
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete App", tint = Color.Red, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
