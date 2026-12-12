package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.LinkPlatform
import com.example.data.model.PublicProfile
import com.example.data.network.LinkPreviewFetcher
import com.example.ui.LinkupViewModel
import com.example.ui.components.SmartLinkPreviewCard
import com.example.util.ImageUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreatePostScreen(
    viewModel: LinkupViewModel,
    myProfile: PublicProfile,
    initialMode: String = "LINK",
    onPublished: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedType by remember(initialMode) { mutableStateOf(initialMode) }
    var caption by remember { mutableStateOf("") }
    var visibility by remember { mutableStateOf("PUBLIC") }
    var mediaData by remember { mutableStateOf("") }
    var videoUrlInput by remember { mutableStateOf("") }

    // Smart Link Preview state
    var linkUrl by remember { mutableStateOf("") }
    var linkPlatform by remember { mutableStateOf(LinkPlatform.YOUTUBE.name) }
    var linkTitle by remember { mutableStateOf("") }
    var linkDescription by remember { mutableStateOf("") }
    var linkThumbnail by remember { mutableStateOf("") }
    var linkChannelName by remember { mutableStateOf("") }
    var isFetchingPreview by remember { mutableStateOf(false) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var showManualMeta by remember { mutableStateOf(false) }

    // Poll state
    var pollQuestion by remember { mutableStateOf("") }
    val pollOptions = remember { mutableStateListOf("", "") }

    var isUploading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isUploading = true
                ImageUtils.compressUriToDataUri(context, uri, maxDimension = 720, maxChars = 140_000)
                    .onSuccess { mediaData = it }
                    .onFailure { errorMsg = it.localizedMessage ?: "Unable to process image" }
                isUploading = false
            }
        }
    }

    val postTypes = listOf(
        "LINK" to "Smart Link",
        "PHOTO" to "Photo",
        "VIDEO" to "Video",
        "REEL" to "Reel",
        "TEXT" to "Text",
        "POLL" to "Poll",
        "STORY" to "24h Story"
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Create & Share",
                style = MaterialTheme.typography.headlineMedium
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                postTypes.forEach { (typeKey, label) ->
                    FilterChip(
                        selected = selectedType == typeKey,
                        onClick = {
                            selectedType = typeKey
                            errorMsg = null
                        },
                        label = { Text(label) },
                        modifier = Modifier.testTag("create_type_$typeKey")
                    )
                }
            }

            // Smart Link Preview Builder
            if (selectedType == "LINK") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Smart Link Preview", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "Paste any YouTube, Instagram, Facebook, Telegram, TikTok, X, Pinterest, or website URL.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = linkUrl,
                                onValueChange = { linkUrl = it.take(1000) },
                                label = { Text("Paste URL") },
                                placeholder = { Text("https://youtube.com/watch?v=...") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("link_url_input")
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    previewError = null
                                    isFetchingPreview = true
                                    scope.launch {
                                        LinkPreviewFetcher.fetchPreview(linkUrl)
                                            .onSuccess { meta ->
                                                linkUrl = meta.normalizedUrl
                                                linkPlatform = meta.platform.name
                                                linkTitle = meta.title
                                                linkDescription = meta.description
                                                linkThumbnail = meta.thumbnailUrl
                                                linkChannelName = meta.channelName
                                                showManualMeta = !meta.metadataFetched
                                                if (!meta.metadataFetched) {
                                                    previewError = "Metadata unavailable from target site. You can add title, description, or thumbnail manually below."
                                                }
                                            }
                                            .onFailure { err ->
                                                previewError = err.localizedMessage ?: "Invalid URL"
                                            }
                                        isFetchingPreview = false
                                    }
                                },
                                enabled = !isFetchingPreview && linkUrl.isNotBlank(),
                                modifier = Modifier.testTag("fetch_preview_button")
                            ) {
                                if (isFetchingPreview) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                } else {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = "Generate preview", modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Preview")
                                }
                            }
                        }

                        if (previewError != null) {
                            Text(
                                text = previewError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }

                        TextButton(onClick = { showManualMeta = !showManualMeta }) {
                            Text(if (showManualMeta) "Hide manual metadata fields" else "Edit preview details manually")
                        }

                        if (showManualMeta) {
                            OutlinedTextField(
                                value = linkTitle,
                                onValueChange = { linkTitle = it.take(300) },
                                label = { Text("Preview Title") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = linkChannelName,
                                onValueChange = { linkChannelName = it.take(150) },
                                label = { Text("Channel / Site Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = linkDescription,
                                onValueChange = { linkDescription = it.take(800) },
                                label = { Text("Description") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = linkThumbnail,
                                onValueChange = { linkThumbnail = it.take(1000) },
                                label = { Text("Thumbnail Image URL (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (linkUrl.isNotBlank() && (linkTitle.isNotBlank() || linkThumbnail.isNotBlank() || linkChannelName.isNotBlank())) {
                            SmartLinkPreviewCard(
                                url = LinkPreviewFetcher.normalizeAndValidateUrl(linkUrl) ?: linkUrl,
                                platformRaw = linkPlatform,
                                title = linkTitle,
                                description = linkDescription,
                                thumbnail = linkThumbnail,
                                channelName = linkChannelName
                            )
                        }
                    }
                }
            }

            // Photo / Story Media Picker
            if (selectedType == "PHOTO" || selectedType == "STORY") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_photo_button")
                        ) {
                            Icon(Icons.Default.Image, contentDescription = "Pick Photo")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (mediaData.isBlank()) "Choose Photo from Gallery" else "Change Selected Photo")
                        }

                        if (mediaData.isNotBlank()) {
                            val bytes = remember(mediaData) { ImageUtils.decodeDataUriToBytes(mediaData) }
                            AsyncImage(
                                model = bytes ?: mediaData,
                                contentDescription = "Selected preview",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(4f / 3f)
                                    .clip(RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                }
            }

            // Video / Reel URL
            if (selectedType == "VIDEO" || selectedType == "REEL") {
                OutlinedTextField(
                    value = videoUrlInput,
                    onValueChange = { videoUrlInput = it.take(1000) },
                    label = { Text(if (selectedType == "REEL") "Short Reel Video URL" else "Video URL (YouTube / MP4)") },
                    leadingIcon = { Icon(Icons.Default.VideoLibrary, contentDescription = null) },
                    supportingText = { Text("Supports public https video links") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Poll Builder
            if (selectedType == "POLL") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Poll, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Create Poll", style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedTextField(
                            value = pollQuestion,
                            onValueChange = { pollQuestion = it.take(300) },
                            label = { Text("Poll Question") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        pollOptions.forEachIndexed { idx, opt ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = opt,
                                    onValueChange = { pollOptions[idx] = it.take(80) },
                                    label = { Text("Option ${idx + 1}") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                if (pollOptions.size > 2) {
                                    IconButton(onClick = { pollOptions.removeAt(idx) }) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove option")
                                    }
                                }
                            }
                        }
                        if (pollOptions.size < 6) {
                            TextButton(onClick = { pollOptions.add("") }) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add Option")
                            }
                        }
                    }
                }
            }

            // Caption Input (with auto #hashtag & @mention extraction)
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it.take(2000) },
                label = { Text(if (selectedType == "STORY") "Story Caption (optional)" else "Caption, #hashtags, and @mentions") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_caption_input")
            )

            // Visibility Selector
            Text("Visibility", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val visOptions = if (selectedType == "STORY") listOf("PUBLIC", "FRIENDS") else listOf("PUBLIC", "FOLLOWERS", "FRIENDS", "PRIVATE")
                visOptions.forEach { vis ->
                    FilterChip(
                        selected = visibility == vis,
                        onClick = { visibility = vis },
                        label = { Text(vis) }
                    )
                }
            }

            if (isUploading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(
                onClick = {
                    errorMsg = null
                    val hashtags = Regex("#([a-zA-Z0-9_]+)").findAll(caption).map { it.groupValues[1] }.toList()
                    val mentions = Regex("@([a-zA-Z0-9_]+)").findAll(caption).map { it.groupValues[1] }.toList()

                    scope.launch {
                        isUploading = true
                        val result: Result<Any> = when (selectedType) {
                            "STORY" -> {
                                if (mediaData.isBlank()) {
                                    Result.failure(IllegalArgumentException("Please select a photo for your 24h story"))
                                } else {
                                    viewModel.createStory(myProfile, mediaData, "PHOTO", caption, visibility)
                                }
                            }
                            "LINK" -> {
                                val validUrl = LinkPreviewFetcher.normalizeAndValidateUrl(linkUrl)
                                if (validUrl == null) {
                                    Result.failure(IllegalArgumentException("Please enter a valid public http/https URL"))
                                } else {
                                    viewModel.createPost(
                                        author = myProfile,
                                        postType = "LINK",
                                        caption = caption,
                                        linkUrl = validUrl,
                                        linkPlatform = linkPlatform,
                                        linkTitle = linkTitle.ifBlank { validUrl },
                                        linkDescription = linkDescription,
                                        linkThumbnail = linkThumbnail,
                                        linkChannelName = linkChannelName,
                                        hashtags = hashtags,
                                        mentions = mentions,
                                        visibility = visibility
                                    )
                                }
                            }
                            "PHOTO" -> {
                                if (mediaData.isBlank()) {
                                    Result.failure(IllegalArgumentException("Please select a photo to publish"))
                                } else {
                                    viewModel.createPost(
                                        author = myProfile,
                                        postType = "PHOTO",
                                        caption = caption,
                                        mediaData = mediaData,
                                        hashtags = hashtags,
                                        mentions = mentions,
                                        visibility = visibility
                                    )
                                }
                            }
                            "VIDEO", "REEL" -> {
                                val validVideo = LinkPreviewFetcher.normalizeAndValidateUrl(videoUrlInput)
                                if (validVideo == null) {
                                    Result.failure(IllegalArgumentException("Please enter a valid public video URL"))
                                } else {
                                    viewModel.createPost(
                                        author = myProfile,
                                        postType = selectedType,
                                        caption = caption,
                                        mediaData = validVideo,
                                        hashtags = hashtags,
                                        mentions = mentions,
                                        visibility = visibility
                                    )
                                }
                            }
                            "POLL" -> {
                                val cleanOpts = pollOptions.map { it.trim() }.filter { it.isNotBlank() }
                                if (cleanOpts.size < 2) {
                                    Result.failure(IllegalArgumentException("Please provide at least 2 poll options"))
                                } else {
                                    viewModel.createPost(
                                        author = myProfile,
                                        postType = "POLL",
                                        caption = caption,
                                        hashtags = hashtags,
                                        mentions = mentions,
                                        visibility = visibility,
                                        pollQuestion = pollQuestion.ifBlank { caption },
                                        pollOptions = cleanOpts
                                    )
                                }
                            }
                            else -> {
                                if (caption.isBlank()) {
                                    Result.failure(IllegalArgumentException("Post caption cannot be empty"))
                                } else {
                                    viewModel.createPost(
                                        author = myProfile,
                                        postType = "TEXT",
                                        caption = caption,
                                        hashtags = hashtags,
                                        mentions = mentions,
                                        visibility = visibility
                                    )
                                }
                            }
                        }
                        isUploading = false
                        result.onSuccess {
                            caption = ""
                            mediaData = ""
                            linkUrl = ""
                            linkTitle = ""
                            linkDescription = ""
                            linkThumbnail = ""
                            videoUrlInput = ""
                            pollQuestion = ""
                            onPublished()
                        }.onFailure { err ->
                            errorMsg = err.localizedMessage ?: "Publish failed"
                        }
                    }
                },
                enabled = !isUploading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("publish_post_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.Publish, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (selectedType == "STORY") "Publish 24h Story" else "Publish to LINKUP")
            }
        }
    }
}
