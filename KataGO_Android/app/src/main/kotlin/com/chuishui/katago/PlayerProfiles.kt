package com.chuishui.katago

import android.content.Context
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.Button
import io.github.composefluent.component.Icon
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Text
import io.github.composefluent.component.TextField
import io.github.composefluent.icons.Icons
import io.github.composefluent.icons.filled.Person
import io.github.composefluent.surface.Card
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class PlayerProfile(context: Context, isAi: Boolean) {
    val target = if (isAi) CropTarget.Ai else CropTarget.Human
    val defaultName = if (isAi) R.string.ai_name else R.string.player_name
    private val prefs = context.getSharedPreferences("player_profiles", Context.MODE_PRIVATE)
    private val nameKey = target.prefix + "name"
    private val avatarKey = target.prefix + "avatar"
    var name by mutableStateOf(prefs.getString(nameKey, "").orEmpty())
        private set
    var avatar by mutableStateOf(prefs.getString(avatarKey, "").orEmpty())
        private set

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { store, key ->
        if (key == nameKey || key == null) name = store.getString(nameKey, "").orEmpty()
        if (key == avatarKey || key == null) avatar = store.getString(avatarKey, "").orEmpty()
    }

    fun observe() = prefs.registerOnSharedPreferenceChangeListener(listener)
    fun dispose() = prefs.unregisterOnSharedPreferenceChangeListener(listener)

    fun rename(input: String) {
        val text = input.filterNot { it.isISOControl() || it == '\u2028' || it == '\u2029' }
        if (text.codePointCount(0, text.length) <= 24) prefs.edit().putString(nameKey, text).apply()
    }

    fun setAvatar(context: Context, uri: String) {
        val old = avatar
        prefs.edit().putString(avatarKey, uri).apply()
        context.removeCroppedImage(target, old)
    }
}

@Composable
private fun rememberPlayer(isAi: Boolean): PlayerProfile {
    val context = LocalContext.current.applicationContext
    val profile = remember(context, isAi) { PlayerProfile(context, isAi) }
    DisposableEffect(profile) {
        profile.observe()
        onDispose { profile.dispose() }
    }
    return profile
}

@Composable
private fun PlayerAvatar(profile: PlayerProfile) {
    val uri = profile.avatar
    val image by produceState<ImageBitmap?>(null, uri) {
        value = if (uri.isEmpty()) null else withContext(Dispatchers.IO) {
            Uri.parse(uri).path?.let { BitmapFactory.decodeFile(it)?.asImageBitmap() }
        }
    }
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(FluentTheme.colors.controlAlt.secondary)
            .border(1.dp, FluentTheme.colors.stroke.card.default, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val photo = image
        if (photo != null) {
            Image(photo, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (profile.target == CropTarget.Ai) {
            Text(stringResource(R.string.ai_name), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        } else {
            Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun PlayerIdentity(isAi: Boolean, modifier: Modifier = Modifier) {
    val profile = rememberPlayer(isAi)
    val fallback = stringResource(profile.defaultName)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        PlayerAvatar(profile)
        Spacer(Modifier.height(4.dp))
        Text(
            profile.name.trim().ifEmpty { fallback }, fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PlayerProfileSettings() {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.profile_title), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        ProfileEditor(false)
        ProfileEditor(true)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileEditor(isAi: Boolean) {
    val profile = rememberPlayer(isAi)
    val context = LocalContext.current
    val crop = rememberImageCropper(profile.target) { profile.setAvatar(context, it) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(if (isAi) R.string.profile_ai else R.string.profile_human), fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PlayerAvatar(profile)
                TextField(
                    modifier = Modifier.weight(1f), value = profile.name, onValueChange = profile::rename,
                    singleLine = true,
                    placeholder = { Text(stringResource(profile.defaultName)) },
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = { crop(null) }) { Text(stringResource(R.string.profile_choose)) }
                if (profile.avatar.isNotEmpty()) {
                    SubtleButton(onClick = { profile.setAvatar(context, "") }) { Text(stringResource(R.string.profile_remove)) }
                }
                SubtleButton(onClick = { profile.rename("") }, disabled = profile.name.isEmpty()) {
                    Text(stringResource(R.string.profile_reset_name))
                }
            }
        }
    }
}
