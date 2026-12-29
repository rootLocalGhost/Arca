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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arca.expressive.storage.StorageNode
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
                    Text(
                        text = node.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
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
                    Text("No readable text found in document", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> SelectionContainer {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(blocks) { block ->
                            Text(
                                text = block.text,
                                style = if (block.isHeading) {
                                    MaterialTheme.typography.titleLarge
                                } else {
                                    MaterialTheme.typography.bodyLarge
                                },
                                fontWeight = if (block.isHeading) FontWeight.Bold else FontWeight.Normal,
                                color = if (block.isHeading) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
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
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
            val parser = factory.newPullParser()
            parser.setInput(input, "UTF-8")

            val para = StringBuilder()
            var inText = false
            var isHeading = false

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name) {
                            "p" -> {
                                para.setLength(0)
                                isHeading = false
                            }
                            "pStyle" -> {
                                val styleVal = parser.getAttributeValue(null, "val")
                                    ?: parser.getAttributeValue("http://schemas.openxmlformats.org/wordprocessingml/2006/main", "val")
                                    ?: ""
                                if (styleVal.contains("Heading", ignoreCase = true) || styleVal.equals("Title", ignoreCase = true)) {
                                    isHeading = true
                                }
                            }
                            "t" -> inText = true
                            "tab" -> para.append('\t')
                            "br" -> para.append('\n')
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inText) para.append(parser.text)
                    }
                    XmlPullParser.END_TAG -> {
                        when (parser.name) {
                            "t" -> inText = false
                            "p" -> {
                                val clean = para.toString().trim()
                                if (clean.isNotEmpty()) {
                                    result.add(DocxBlock(clean, isHeading))
                                }
                            }
                        }
                    }
                }
                event = parser.next()
            }
        }
    }
    return result
}
