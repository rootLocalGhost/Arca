package com.arca.expressive.ui.viewers

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arca.expressive.storage.StorageNode
import com.arca.expressive.ui.util.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.util.zip.ZipFile

private data class DocxBlock(
    val text: String,
    val isHeading: Boolean
)

@Composable
fun DocxViewerScreen(
    node: StorageNode,
    onOpenWith: (StorageNode) -> Unit,
    onShare: (StorageNode) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var blocks by remember(node.path) { mutableStateOf<List<DocxBlock>>(emptyList()) }
    var isLoading by remember(node.path) { mutableStateOf(true) }
    var errorMsg by remember(node.path) { mutableStateOf<String?>(null) }
    var textScale by remember { mutableFloatStateOf(1f) }

    val wordCount = remember(blocks) {
        blocks.sumOf { it.text.split(Regex("\\s+")).count { w -> w.isNotBlank() } }
    }

    LaunchedEffect(node.path) {
        isLoading = true
        errorMsg = null
        val res = withContext(Dispatchers.IO) {
            runCatching { parseDocxBlocks(File(node.path)) }
        }
        res.onSuccess { blocks = it }
            .onFailure { errorMsg = it.message ?: "Unable to read DOCX file" }
        isLoading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = node.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (wordCount > 0) "$wordCount words • ${formatBytes(node.size)}" else formatBytes(node.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { textScale = (textScale - 0.1f).coerceAtLeast(0.8f) }) {
                        Icon(Icons.Rounded.TextDecrease, contentDescription = "Smaller text")
                    }
                    IconButton(onClick = { textScale = (textScale + 0.1f).coerceAtMost(1.5f) }) {
                        Icon(Icons.Rounded.TextIncrease, contentDescription = "Larger text")
                    }
                    IconButton(onClick = { onOpenWith(node) }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open with")
                    }
                    IconButton(onClick = { onShare(node) }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator()
                }
                errorMsg != null -> Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error)
                }
                blocks.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No readable text found in document.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> SelectionContainer {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    blocks.forEach { block ->
                                        Text(
                                            text = block.text,
                                            style = if (block.isHeading) {
                                                MaterialTheme.typography.titleLarge.copy(
                                                    fontSize = (20f * textScale).sp,
                                                    lineHeight = (28f * textScale).sp
                                                )
                                            } else {
                                                MaterialTheme.typography.bodyLarge.copy(
                                                    fontSize = (15.5f * textScale).sp,
                                                    lineHeight = (24f * textScale).sp
                                                )
                                            },
                                            fontWeight = if (block.isHeading) FontWeight.Bold else FontWeight.Normal,
                                            color = if (block.isHeading) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun parseDocxBlocks(file: File): List<DocxBlock> {
    val result = mutableListOf<DocxBlock>()
    ZipFile(file).use { zip ->
        val entry = zip.getEntry("word/document.xml") ?: return emptyList()
        zip.getInputStream(entry).use { input ->
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(input, "UTF-8")

            var eventType = parser.eventType
            val currentPara = StringBuilder()
            var isHeading = false

            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name) {
                            "w:p", "p" -> {
                                currentPara.clear()
                                isHeading = false
                            }
                            "w:pStyle", "pStyle" -> {
                                val valAttr = parser.getAttributeValue(null, "w:val")
                                    ?: parser.getAttributeValue(null, "val")
                                    ?: ""
                                if (valAttr.contains("Heading", ignoreCase = true) ||
                                    valAttr.equals("Title", ignoreCase = true)
                                ) {
                                    isHeading = true
                                }
                            }
                            "w:t", "t" -> {
                                val txt = parser.nextText()
                                if (!txt.isNullOrEmpty()) currentPara.append(txt)
                            }
                            "w:tab", "tab" -> currentPara.append('\t')
                            "w:br", "br" -> currentPara.append('\n')
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "w:p" || parser.name == "p") {
                            val line = currentPara.toString().trim()
                            if (line.isNotEmpty()) {
                                result.add(DocxBlock(line, isHeading))
                            }
                        }
                    }
                }
                eventType = parser.next()
            }
        }
    }
    return result
}
