package com.example.ui.start

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CloudPlaceItem
import com.example.data.RecentPlaceEntry
import com.example.data.RobloxAccountProfile
import com.example.data.StartPageTab
import com.example.engine.PlaceTemplateType
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBlueBright
import com.example.ui.theme.StudioBluePrimary
import com.example.ui.theme.StudioDivider
import com.example.ui.theme.StudioGlassBackdrop
import com.example.ui.theme.StudioGlassBorder
import com.example.ui.theme.StudioGlassSurface
import com.example.ui.theme.StudioPanelBorder
import com.example.ui.theme.StudioPanelHeader
import com.example.ui.theme.StudioPurpleAccent
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.viewmodel.StudioUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun StartPageScreen(
  state: StudioUiState,
  onSelectTab: (StartPageTab) -> Unit,
  onOpenTemplate: (PlaceTemplateType) -> Unit,
  onOpenRecent: (RecentPlaceEntry) -> Unit,
  onRemoveRecent: (RecentPlaceEntry) -> Unit,
  onOpenCloudPlace: (CloudPlaceItem) -> Unit,
  onOpenFilePicker: () -> Unit,
  onOpenAccountModal: () -> Unit,
  onOpenSettingsModal: () -> Unit,
  onOpenAboutModal: () -> Unit,
  onUpdateRecentSearch: (String) -> Unit,
  onUpdateGamesSearch: (String) -> Unit,
) {
  Box(modifier = Modifier.fillMaxSize().background(StudioBackground)) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .statusBarsPadding()
          .navigationBarsPadding()
    ) {
      StartTopBar(
        activeAccount = state.activeAccount,
        onOpenAbout = onOpenAboutModal,
        onOpenSettings = onOpenSettingsModal,
        onOpenAccount = onOpenAccountModal,
      )

      BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp
        if (isWide) {
          Row(modifier = Modifier.fillMaxSize()) {
            StartNavSidebar(
              activeTab = state.activeStartTab,
              onSelectTab = { tab ->
                if (tab == StartPageTab.OpenFile) onOpenFilePicker() else onSelectTab(tab)
              },
            )
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
              StartTabBody(
                state = state,
                onSelectTab = onSelectTab,
                onOpenTemplate = onOpenTemplate,
                onOpenRecent = onOpenRecent,
                onRemoveRecent = onRemoveRecent,
                onOpenCloudPlace = onOpenCloudPlace,
                onOpenFilePicker = onOpenFilePicker,
                onOpenAccountModal = onOpenAccountModal,
                onUpdateRecentSearch = onUpdateRecentSearch,
                onUpdateGamesSearch = onUpdateGamesSearch,
              )
            }
          }
        } else {
          Column(modifier = Modifier.fillMaxSize()) {
            StartNavStrip(
              activeTab = state.activeStartTab,
              onSelectTab = { tab ->
                if (tab == StartPageTab.OpenFile) onOpenFilePicker() else onSelectTab(tab)
              },
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
              StartTabBody(
                state = state,
                onSelectTab = onSelectTab,
                onOpenTemplate = onOpenTemplate,
                onOpenRecent = onOpenRecent,
                onRemoveRecent = onRemoveRecent,
                onOpenCloudPlace = onOpenCloudPlace,
                onOpenFilePicker = onOpenFilePicker,
                onOpenAccountModal = onOpenAccountModal,
                onUpdateRecentSearch = onUpdateRecentSearch,
                onUpdateGamesSearch = onUpdateGamesSearch,
              )
            }
          }
        }
      }
    }

    if (state.isCreatingPlace) {
      Box(
        modifier = Modifier.fillMaxSize().background(StudioGlassBackdrop),
        contentAlignment = Alignment.Center,
      ) {
        Surface(
          color = StudioGlassSurface,
          shape = RoundedCornerShape(16.dp),
          modifier =
            Modifier
              .border(1.dp, StudioGlassBorder, RoundedCornerShape(16.dp))
              .testTag("creating_place_overlay"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            CircularProgressIndicator(
              color = StudioBluePrimary,
              modifier = Modifier.size(26.dp),
              strokeWidth = 3.dp,
            )
            Text(
              text = "Creating your place...",
              style = MaterialTheme.typography.titleMedium,
              color = StudioTextPrimary,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StartTopBar(
  activeAccount: RobloxAccountProfile?,
  onOpenAbout: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenAccount: () -> Unit,
) {
  Surface(
    color = StudioSurface,
    modifier = Modifier.fillMaxWidth().border(0.5.dp, StudioDivider),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Image(
        painter = painterResource(id = R.drawable.app_icon_studio_cube_1795789545992),
        contentDescription = "Mobile Studio icon",
        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)),
        contentScale = ContentScale.Crop,
      )
      Spacer(modifier = Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = "Mobile Studio",
            style = MaterialTheme.typography.titleMedium,
            color = StudioTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.width(6.dp))
          Box(
            modifier =
              Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(StudioBluePrimary.copy(alpha = 0.2f))
                .border(1.dp, StudioBluePrimary.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 1.dp)
          ) {
            Text(
              text = "v2.5",
              style = MaterialTheme.typography.labelSmall,
              color = StudioBlueBright,
            )
          }
        }
      }

      IconButton(
        onClick = onOpenAbout,
        modifier = Modifier.size(44.dp).testTag("start_info_button"),
      ) {
        Icon(
          imageVector = Icons.Default.Info,
          contentDescription = "About Mobile Studio",
          tint = StudioTextSecondary,
        )
      }

      IconButton(
        onClick = onOpenSettings,
        modifier = Modifier.size(44.dp).testTag("start_settings_button"),
      ) {
        Icon(
          imageVector = Icons.Default.Settings,
          contentDescription = "Studio Settings",
          tint = StudioTextSecondary,
        )
      }

      Spacer(modifier = Modifier.width(4.dp))

      Surface(
        onClick = onOpenAccount,
        color = StudioSurfaceVariant,
        shape = RoundedCornerShape(20.dp),
        modifier =
          Modifier
            .border(1.dp, StudioPanelBorder, RoundedCornerShape(20.dp))
            .testTag("start_account_dropdown"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          AvatarHeadshot(account = activeAccount, sizeDp = 24)
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = activeAccount?.displayName ?: "Guest",
            style = MaterialTheme.typography.labelLarge,
            color = StudioTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Icon(
            imageVector = Icons.Default.ArrowDropDown,
            contentDescription = "Account menu",
            tint = StudioTextSecondary,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun StartNavSidebar(
  activeTab: StartPageTab,
  onSelectTab: (StartPageTab) -> Unit,
) {
  Column(
    modifier =
      Modifier
        .width(200.dp)
        .fillMaxHeight()
        .background(StudioSurface)
        .border(0.5.dp, StudioDivider)
        .padding(10.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    StartPageTab.entries.forEach { tab ->
      val selected = tab == activeTab
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) StudioBluePrimary.copy(alpha = 0.2f) else Color.Transparent)
            .clickable { onSelectTab(tab) }
            .padding(horizontal = 12.dp, vertical = 11.dp)
            .testTag("start_nav_${tab.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = tabIcon(tab),
          contentDescription = tab.label,
          tint = if (selected) StudioBlueBright else StudioTextSecondary,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = tab.label,
          style = MaterialTheme.typography.labelLarge,
          color = if (selected) StudioTextPrimary else StudioTextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun StartNavStrip(
  activeTab: StartPageTab,
  onSelectTab: (StartPageTab) -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(StudioSurface)
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    StartPageTab.entries.forEach { tab ->
      val selected = tab == activeTab
      Surface(
        onClick = { onSelectTab(tab) },
        color = if (selected) StudioBluePrimary else StudioSurfaceVariant,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.testTag("start_nav_${tab.name.lowercase()}"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = tabIcon(tab),
            contentDescription = tab.label,
            tint = if (selected) Color.White else StudioTextSecondary,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = tab.label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Color.White else StudioTextSecondary,
          )
        }
      }
    }
  }
}

private fun tabIcon(tab: StartPageTab): ImageVector =
  when (tab) {
    StartPageTab.Home -> Icons.Default.Home
    StartPageTab.Recent -> Icons.Default.History
    StartPageTab.MyGames -> Icons.Default.SportsEsports
    StartPageTab.SharedWithMe -> Icons.Default.People
    StartPageTab.GroupGames -> Icons.Default.Groups
    StartPageTab.OpenFile -> Icons.Default.FolderOpen
  }

@Composable
private fun StartTabBody(
  state: StudioUiState,
  onSelectTab: (StartPageTab) -> Unit,
  onOpenTemplate: (PlaceTemplateType) -> Unit,
  onOpenRecent: (RecentPlaceEntry) -> Unit,
  onRemoveRecent: (RecentPlaceEntry) -> Unit,
  onOpenCloudPlace: (CloudPlaceItem) -> Unit,
  onOpenFilePicker: () -> Unit,
  onOpenAccountModal: () -> Unit,
  onUpdateRecentSearch: (String) -> Unit,
  onUpdateGamesSearch: (String) -> Unit,
) {
  when (state.activeStartTab) {
    StartPageTab.Home ->
      HomeStartContent(
        state = state,
        onOpenTemplate = onOpenTemplate,
        onOpenFilePicker = onOpenFilePicker,
        onSeeAllRecent = { onSelectTab(StartPageTab.Recent) },
        onOpenRecent = onOpenRecent,
        onRemoveRecent = onRemoveRecent,
      )
    StartPageTab.Recent ->
      RecentTabContent(
        recents = state.recentPlaces,
        searchQuery = state.recentSearchQuery,
        onSearchChange = onUpdateRecentSearch,
        onOpenRecent = onOpenRecent,
        onRemoveRecent = onRemoveRecent,
      )
    StartPageTab.MyGames ->
      GamesListContent(
        title = "My Games",
        subtitle =
          if (state.activeAccount == null)
            "Saved local places on this device. Sign in with Roblox to view your cloud experiences."
          else
            "Places for @${state.activeAccount.username} & local device builds",
        items = state.localSavedGames + state.cloudUserGames,
        isLoading = state.isLoadingGames,
        isGuest = state.activeAccount == null,
        searchQuery = state.gamesSearchQuery,
        onSearchChange = onUpdateGamesSearch,
        onOpenItem = onOpenCloudPlace,
        onConnectAccount = onOpenAccountModal,
        onCreateNew = { onOpenTemplate(PlaceTemplateType.Baseplate) },
      )
    StartPageTab.SharedWithMe ->
      GamesListContent(
        title = "Shared With Me",
        subtitle =
          if (state.activeAccount == null)
            "Sign in with a Roblox Account to view Team Create places shared with you."
          else
            "No Team Create places shared with @${state.activeAccount.username} right now.",
        items = emptyList(),
        isLoading = state.isLoadingGames,
        isGuest = state.activeAccount == null,
        searchQuery = state.gamesSearchQuery,
        onSearchChange = onUpdateGamesSearch,
        onOpenItem = onOpenCloudPlace,
        onConnectAccount = onOpenAccountModal,
        onCreateNew = { onOpenTemplate(PlaceTemplateType.Baseplate) },
      )
    StartPageTab.GroupGames ->
      GamesListContent(
        title = "Group Games",
        subtitle =
          if (state.activeAccount == null)
            "Sign in with a Roblox Account to browse experiences from your Roblox groups."
          else
            "Group experiences for @${state.activeAccount.username}",
        items = state.groupGames,
        isLoading = state.isLoadingGames,
        isGuest = state.activeAccount == null,
        searchQuery = state.gamesSearchQuery,
        onSearchChange = onUpdateGamesSearch,
        onOpenItem = onOpenCloudPlace,
        onConnectAccount = onOpenAccountModal,
        onCreateNew = { onOpenTemplate(PlaceTemplateType.Baseplate) },
      )
    StartPageTab.OpenFile -> Unit
  }
}

@Composable
private fun HomeStartContent(
  state: StudioUiState,
  onOpenTemplate: (PlaceTemplateType) -> Unit,
  onOpenFilePicker: () -> Unit,
  onSeeAllRecent: () -> Unit,
  onOpenRecent: (RecentPlaceEntry) -> Unit,
  onRemoveRecent: (RecentPlaceEntry) -> Unit,
) {
  val greeting = remember {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    when {
      hour < 12 -> "Good morning"
      hour < 18 -> "Good afternoon"
      else -> "Good evening"
    }
  }
  val userName = state.activeAccount?.displayName ?: "Builder"

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    item {
      GreetingBanner(
        greeting = "$greeting, $userName! What are we building today?",
        account = state.activeAccount,
        onNewBaseplate = { onOpenTemplate(PlaceTemplateType.Baseplate) },
        onOpenFile = onOpenFilePicker,
      )
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Start creating",
          style = MaterialTheme.typography.titleMedium,
          color = StudioTextPrimary,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          items(PlaceTemplateType.entries) { tpl ->
            TemplateCard(template = tpl, onClick = { onOpenTemplate(tpl) })
          }
        }
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Recent",
          style = MaterialTheme.typography.titleMedium,
          color = StudioTextPrimary,
        )
        TextButton(onClick = onSeeAllRecent, modifier = Modifier.testTag("home_see_all_recent")) {
          Text("See all", color = StudioBlueBright)
          Spacer(modifier = Modifier.width(4.dp))
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = "See all recent",
            tint = StudioBlueBright,
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }

    if (state.recentPlaces.isEmpty()) {
      item {
        Surface(
          color = StudioSurface,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, StudioDivider, RoundedCornerShape(12.dp)),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Default.History,
              contentDescription = null,
              tint = StudioTextMuted,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
              text = "Open a template or .rbxl/.rbxlx file to see it appear in Recent.",
              style = MaterialTheme.typography.bodyMedium,
              color = StudioTextSecondary,
            )
          }
        }
      }
    } else {
      items(state.recentPlaces.take(5), key = { it.id }) { entry ->
        RecentPlaceRow(
          entry = entry,
          onClick = { onOpenRecent(entry) },
          onLongPress = { onRemoveRecent(entry) },
        )
      }
    }
  }
}

@Composable
private fun GreetingBanner(
  greeting: String,
  account: RobloxAccountProfile?,
  onNewBaseplate: () -> Unit,
  onOpenFile: () -> Unit,
) {
  val inf = rememberInfiniteTransition(label = "banner_shimmer")
  val shift by
    inf.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(4800, easing = LinearEasing), RepeatMode.Reverse),
      label = "shift",
    )

  AnimatedVisibility(visible = true, enter = fadeIn() + slideInVertically { -12 }) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(16.dp))
          .background(
            Brush.linearGradient(
              colors =
                listOf(
                  Color(0xFF192447),
                  Color(0xFF202A54).copy(alpha = 0.85f + shift * 0.15f),
                  Color(0xFF261D46),
                ),
              start = Offset(0f, 0f),
              end = Offset(900f * (0.6f + shift * 0.4f), 400f),
            )
          )
          .border(1.dp, StudioBluePrimary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
          .padding(18.dp)
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          AvatarHeadshot(account = account, sizeDp = 50)
          Spacer(modifier = Modifier.width(14.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = greeting,
              style = MaterialTheme.typography.titleLarge,
              color = StudioTextPrimary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text =
                if (account != null) "@${account.username} • Studio Workspace Ready"
                else "Studio Workspace Ready • Local & .rbxlx Projects",
              style = MaterialTheme.typography.bodySmall,
              color = StudioTextSecondary,
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Button(
            onClick = onNewBaseplate,
            colors = ButtonDefaults.buttonColors(containerColor = StudioBluePrimary),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.testTag("banner_new_baseplate"),
          ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("New Baseplate")
          }
          OutlinedButton(
            onClick = onOpenFile,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = StudioTextPrimary),
            modifier = Modifier.testTag("banner_open_file"),
          ) {
            Icon(
              Icons.Default.FolderOpen,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Open File")
          }
        }
      }
    }
  }
}

@Composable
private fun TemplateCard(
  template: PlaceTemplateType,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    color = StudioSurface,
    shape = RoundedCornerShape(12.dp),
    modifier =
      Modifier
        .width(178.dp)
        .border(1.dp, StudioPanelBorder, RoundedCornerShape(12.dp))
        .testTag("template_card_${template.name.lowercase()}"),
  ) {
    Column {
      TemplateThumbnailPreview(
        template = template,
        modifier = Modifier.fillMaxWidth().height(102.dp),
      )
      Column(modifier = Modifier.padding(12.dp)) {
        Text(
          text = template.title,
          style = MaterialTheme.typography.titleSmall,
          color = StudioTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = template.subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = StudioTextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun TemplateThumbnailPreview(template: PlaceTemplateType, modifier: Modifier = Modifier) {
  Canvas(
    modifier =
      modifier.background(
        Brush.verticalGradient(
          when (template) {
            PlaceTemplateType.Baseplate -> listOf(Color(0xFF1F3B6E), Color(0xFF5D89C7))
            PlaceTemplateType.ClassicBaseplate -> listOf(Color(0xFF4287F5), Color(0xFFAAD2FA))
            PlaceTemplateType.EmptyPlace -> listOf(Color(0xFF141B2D), Color(0xFF233252))
          }
        )
      )
  ) {
    val w = size.width
    val h = size.height
    if (template == PlaceTemplateType.EmptyPlace) {
      drawCircle(color = Color(0x40FFFFFF), radius = h * 0.16f, center = Offset(w * 0.78f, h * 0.28f))
      for (i in -3..3) {
        val xOff = w * 0.5f + i * (w * 0.14f)
        drawLine(
          color = Color(0x28FFFFFF),
          start = Offset(xOff, h * 0.65f),
          end = Offset(w * 0.5f + i * (w * 0.35f), h),
          strokeWidth = 1.2f,
        )
      }
      return@Canvas
    }

    val floorColor =
      if (template == PlaceTemplateType.ClassicBaseplate) Color(0xFFA3A2A5) else Color(0xFF5B5D69)
    val floorEdge =
      if (template == PlaceTemplateType.ClassicBaseplate) Color(0xFF7B7A7D) else Color(0xFF3E404A)

    val plate =
      Path().apply {
        moveTo(w * 0.08f, h * 0.72f)
        lineTo(w * 0.50f, h * 0.44f)
        lineTo(w * 0.92f, h * 0.72f)
        lineTo(w * 0.50f, h * 0.96f)
        close()
      }
    drawPath(plate, color = floorColor)
    drawPath(plate, color = floorEdge, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))

    // Spawn pad in center
    val spawn =
      Path().apply {
        moveTo(w * 0.38f, h * 0.68f)
        lineTo(w * 0.50f, h * 0.60f)
        lineTo(w * 0.62f, h * 0.68f)
        lineTo(w * 0.50f, h * 0.76f)
        close()
      }
    drawPath(spawn, color = Color(0xFFD1D5DB))
    drawCircle(color = StudioBluePrimary, radius = 6f, center = Offset(w * 0.5f, h * 0.68f))
  }
}

@Composable
private fun RecentTabContent(
  recents: List<RecentPlaceEntry>,
  searchQuery: String,
  onSearchChange: (String) -> Unit,
  onOpenRecent: (RecentPlaceEntry) -> Unit,
  onRemoveRecent: (RecentPlaceEntry) -> Unit,
) {
  val filtered =
    remember(recents, searchQuery) {
      if (searchQuery.isBlank()) recents
      else recents.filter { it.title.contains(searchQuery, ignoreCase = true) }
    }

  Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
    StudioSearchField(
      value = searchQuery,
      onValueChange = onSearchChange,
      placeholder = "Search recent places and files...",
      testTag = "recent_search_input",
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = "Places and files you opened lately. Long-press one to remove it.",
      style = MaterialTheme.typography.bodySmall,
      color = StudioTextSecondary,
    )
    Spacer(modifier = Modifier.height(12.dp))
    if (filtered.isEmpty()) {
      EmptyListCard("No matching recent places found.")
    } else {
      LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(filtered, key = { it.id }) { entry ->
          RecentPlaceRow(
            entry = entry,
            onClick = { onOpenRecent(entry) },
            onLongPress = { onRemoveRecent(entry) },
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentPlaceRow(
  entry: RecentPlaceEntry,
  onClick: () -> Unit,
  onLongPress: () -> Unit,
) {
  val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
  Surface(
    color = StudioSurface,
    shape = RoundedCornerShape(10.dp),
    modifier =
      Modifier
        .fillMaxWidth()
        .border(1.dp, StudioDivider, RoundedCornerShape(10.dp))
        .combinedClickable(onClick = onClick, onLongClick = onLongPress)
        .testTag("recent_item_${entry.id}"),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TemplateThumbnailPreview(
        template = entry.templateType,
        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
      )
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = entry.title,
          style = MaterialTheme.typography.titleSmall,
          color = StudioTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${entry.subtitle} • ${fmt.format(Date(entry.updatedEpochMs))}",
          style = MaterialTheme.typography.bodySmall,
          color = StudioTextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun GamesListContent(
  title: String,
  subtitle: String,
  items: List<CloudPlaceItem>,
  isLoading: Boolean,
  isGuest: Boolean,
  searchQuery: String,
  onSearchChange: (String) -> Unit,
  onOpenItem: (CloudPlaceItem) -> Unit,
  onConnectAccount: () -> Unit,
  onCreateNew: () -> Unit,
) {
  val filtered =
    remember(items, searchQuery) {
      if (searchQuery.isBlank()) items
      else items.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

  Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(title, style = MaterialTheme.typography.titleLarge, color = StudioTextPrimary)
      if (isGuest) {
        TextButton(onClick = onConnectAccount) { Text("Sign in", color = StudioBlueBright) }
      }
    }
    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
    Spacer(modifier = Modifier.height(10.dp))
    StudioSearchField(
      value = searchQuery,
      onValueChange = onSearchChange,
      placeholder = "Search $title...",
      testTag = "games_search_input",
    )
    Spacer(modifier = Modifier.height(12.dp))
    if (isLoading) {
      Row(
        modifier = Modifier.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = StudioBluePrimary)
        Text("Loading Roblox experiences...", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
      }
    }
    if (filtered.isEmpty() && !isLoading) {
      EmptyListCard(
        message =
          if (isGuest) "Sign in with your Roblox Account to sync experiences, or create a new Baseplate."
          else "No places found here yet. Create a Baseplate or save a copy to this device.",
        actionLabel = if (isGuest) "Sign in with Roblox" else "Create Baseplate",
        onAction = if (isGuest) onConnectAccount else onCreateNew,
      )
    } else {
      LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(filtered, key = { it.id }) { item ->
          Surface(
            onClick = { onOpenItem(item) },
            color = StudioSurface,
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier
                .fillMaxWidth()
                .border(1.dp, StudioPanelBorder, RoundedCornerShape(12.dp))
                .testTag("game_card_${item.id}"),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (item.thumbnailUrl != null) {
                AsyncImage(
                  model = item.thumbnailUrl,
                  contentDescription = "${item.name} thumbnail",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
                )
              } else {
                TemplateThumbnailPreview(
                  template = item.templateType,
                  modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
                )
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  item.name,
                  style = MaterialTheme.typography.titleSmall,
                  color = StudioTextPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  "${item.ownerLabel} • ${item.updatedLabel}",
                  style = MaterialTheme.typography.bodySmall,
                  color = StudioTextSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Icon(
                imageVector = Icons.Default.Public,
                contentDescription = "Open place",
                tint = StudioBlueBright,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StudioSearchField(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  testTag: String,
) {
  OutlinedTextField(
    value = value,
    onValueChange = onValueChange,
    singleLine = true,
    placeholder = { Text(placeholder, color = StudioTextMuted) },
    leadingIcon = {
      Icon(Icons.Default.Search, contentDescription = "Search", tint = StudioTextSecondary)
    },
    colors =
      OutlinedTextFieldDefaults.colors(
        focusedBorderColor = StudioBluePrimary,
        unfocusedBorderColor = StudioPanelBorder,
        focusedContainerColor = StudioSurface,
        unfocusedContainerColor = StudioSurface,
        focusedTextColor = StudioTextPrimary,
        unfocusedTextColor = StudioTextPrimary,
      ),
    shape = RoundedCornerShape(10.dp),
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  )
}

@Composable
private fun EmptyListCard(
  message: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
) {
  Surface(
    color = StudioSurface,
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier.fillMaxWidth().border(1.dp, StudioDivider, RoundedCornerShape(12.dp)),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(message, style = MaterialTheme.typography.bodyMedium, color = StudioTextSecondary)
      if (actionLabel != null && onAction != null) {
        Button(
          onClick = onAction,
          colors = ButtonDefaults.buttonColors(containerColor = StudioBluePrimary),
        ) {
          Text(actionLabel)
        }
      }
    }
  }
}

@Composable
fun AvatarHeadshot(account: RobloxAccountProfile?, sizeDp: Int) {
  val mod = Modifier.size(sizeDp.dp).clip(CircleShape).border(1.dp, StudioPanelBorder, CircleShape)
  if (account?.avatarUrl != null) {
    AsyncImage(
      model = account.avatarUrl,
      contentDescription = "@${account.username} avatar",
      placeholder = painterResource(id = R.drawable.img_default_avatar),
      error = painterResource(id = R.drawable.img_default_avatar),
      contentScale = ContentScale.Crop,
      modifier = mod,
    )
  } else {
    Image(
      painter = painterResource(id = R.drawable.img_default_avatar),
      contentDescription = "Default builder avatar",
      contentScale = ContentScale.Crop,
      modifier = mod,
    )
  }
}
