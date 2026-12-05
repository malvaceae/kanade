package me.mallows.kanade

import android.content.res.Configuration
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import me.mallows.kanade.playback.forMedia
import me.mallows.kanade.ui.selection.SELECTION_BAR_MS
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.ui.res.stringResource
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import me.mallows.kanade.ui.player.LocalPlaybackPosition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.unit.Dp
import me.mallows.kanade.ui.common.NavItem
import me.mallows.kanade.ui.common.AppNavBarHeight
import me.mallows.kanade.ui.common.AppNavBar
import me.mallows.kanade.ui.common.showMessage
import me.mallows.kanade.playback.PlaybackEvent
import androidx.compose.ui.platform.LocalResources
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import me.mallows.kanade.ui.common.AppNavRail
import me.mallows.kanade.ui.common.AppNavRailWidth
import me.mallows.kanade.ui.common.horizontalSafe
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import me.mallows.kanade.core.data.db.TrackEntity
import me.mallows.kanade.ui.common.LocalBottomBarActive
import me.mallows.kanade.ui.common.LocalIsPlaying
import me.mallows.kanade.ui.common.LocalPlaySource
import me.mallows.kanade.ui.common.LocalShowMessage
import me.mallows.kanade.ui.common.LocalShowUndo
import me.mallows.kanade.ui.common.showUndo
import me.mallows.kanade.playback.PlaySource
import me.mallows.kanade.ui.common.LocalSnackbarHost
import me.mallows.kanade.ui.equalizer.EqualizerScreen
import me.mallows.kanade.ui.library.GroupDetailScreen
import me.mallows.kanade.ui.library.ArtistDetailScreen
import androidx.navigation3.runtime.NavKey
import me.mallows.kanade.ui.library.LibraryHomeScreen
import me.mallows.kanade.core.data.library.GroupKind
import me.mallows.kanade.ui.library.LibraryTab
import me.mallows.kanade.ui.library.CategoryScreen
import me.mallows.kanade.ui.about.AboutScreen
import me.mallows.kanade.update.PlayUpdates
import me.mallows.kanade.update.UpdateEvent
import me.mallows.kanade.ui.about.License
import me.mallows.kanade.ui.about.LicenseTextScreen
import me.mallows.kanade.ui.about.LicensesScreen
import me.mallows.kanade.ui.about.PrivacyPolicyScreen
import me.mallows.kanade.ui.library.LibraryViewModel
import me.mallows.kanade.ui.library.ScanFoldersScreen
import me.mallows.kanade.ui.permission.AudioPermissionGate
import me.mallows.kanade.ui.player.MiniPlayer
import me.mallows.kanade.ui.playlist.AddToPlaylistSheet
import me.mallows.kanade.ui.playlist.PlaylistDetailScreen
import me.mallows.kanade.ui.playlist.PlaylistsTab
import me.mallows.kanade.ui.queue.QueueScreen
import me.mallows.kanade.ui.search.SearchScreen
import me.mallows.kanade.ui.player.PlayerScreen
import me.mallows.kanade.ui.player.PlayerViewModel
import me.mallows.kanade.ui.selection.TrackActions
import me.mallows.kanade.ui.selection.navigationBarHeight

@OptIn(ExperimentalLayoutApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun MainNavigation(
  openPlayerRequest: MutableState<Boolean> = remember { mutableStateOf(false) },
  updates: PlayUpdates? = null,
  playerViewModel: PlayerViewModel = hiltViewModel(),
  libraryViewModel: LibraryViewModel = hiltViewModel(),
) {
  val backStack = rememberNavBackStack(Library)
  LaunchedEffect(openPlayerRequest.value) {
    if (openPlayerRequest.value) {
      if (backStack.lastOrNull() != Player) backStack.add(Player)
      openPlayerRequest.value = false
    }
  }
  val player by playerViewModel.state.collectAsStateWithLifecycle()
  val sleep by playerViewModel.sleep.collectAsStateWithLifecycle()
  val lyrics by playerViewModel.lyrics.collectAsStateWithLifecycle()
  val videoFrame by playerViewModel.videoFrame.collectAsStateWithLifecycle()
  val playSource by playerViewModel.source.collectAsStateWithLifecycle()
  val snackbar = remember { SnackbarHostState() }
  val appScope = rememberCoroutineScope()
  val undoLabel = stringResource(R.string.action_undo)
  val resources = LocalResources.current
  LaunchedEffect(Unit) {
    libraryViewModel.scanResults.collect { r ->
      snackbar.showMessage(resources.getQuantityString(R.plurals.scan_result, r.included, r.included))
    }
  }
  LaunchedEffect(Unit) {
    playerViewModel.events.collect { event ->
      val text = when (event) {
        PlaybackEvent.FILE_NOT_FOUND -> R.string.message_file_not_found
        PlaybackEvent.UNPLAYABLE -> R.string.message_unplayable
        PlaybackEvent.EXTERNAL_UNPLAYABLE -> R.string.message_external_unplayable
        PlaybackEvent.ERROR -> R.string.message_playback_error
      }
      snackbar.showMessage(resources.getString(text))
    }
  }
  LaunchedEffect(updates) {
    updates?.events?.collect { event ->
      val text = when (event) {
        UpdateEvent.DOWNLOADED -> {
          // 押すか、他の知らせに替わるまで出し続けるので、待たずに次の知らせを受け取る
          appScope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
              resources.getString(R.string.message_update_downloaded),
              actionLabel = resources.getString(R.string.action_restart),
              duration = SnackbarDuration.Indefinite,
            )
            if (result == SnackbarResult.ActionPerformed) updates.complete()
          }
          return@collect
        }
        UpdateEvent.UP_TO_DATE -> R.string.message_update_latest
        UpdateEvent.DOWNLOADING -> R.string.message_update_downloading
        UpdateEvent.FAILED -> R.string.message_update_failed
      }
      snackbar.showMessage(resources.getString(text))
    }
  }
  val bottomBarActive = remember { mutableStateOf(false) }
  var videoFullscreen by remember { mutableStateOf(false) }
  var pendingAdd by remember { mutableStateOf<List<TrackEntity>?>(null) }

  val actions = remember(playerViewModel) {
    object : TrackActions {
      override fun play(tracks: List<TrackEntity>, index: Int, source: PlaySource?) = playerViewModel.play(tracks, index, source)
      override fun resume() = playerViewModel.resume()
      override fun shufflePlay(tracks: List<TrackEntity>, source: PlaySource?) = playerViewModel.shufflePlay(tracks, source)
      override fun openPlayer() {
        if (backStack.lastOrNull() != Player) backStack.add(Player)
      }
      override fun playNext(tracks: List<TrackEntity>) = playerViewModel.playNext(tracks)
      override fun addToQueue(tracks: List<TrackEntity>) = playerViewModel.addToQueue(tracks)
      override fun addToPlaylist(tracks: List<TrackEntity>) {
        pendingAdd = tracks
      }
    }
  }
  val top = backStack.lastOrNull()
  // 起動直後は、つながっても曲がまだ入っていないことがある。外から開いたファイルのプレイヤーを曲が入る前に閉じないよう、
  // 一度曲が入るまでは閉じない
  var hadMedia by remember { mutableStateOf(false) }
  LaunchedEffect(player.hasMedia) { if (player.hasMedia) hadMedia = true }
  LaunchedEffect(player.connected, player.hasMedia) {
    if (player.connected && !player.hasMedia && hadMedia && Player in backStack) {
      while (backStack.isNotEmpty() && backStack.last() != Player) backStack.removeLastOrNull()
      backStack.removeLastOrNull()
    }
  }
  val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
  var landscapeVideoInline by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(landscape) { if (!landscape) landscapeVideoInline = false }
  // 全画面に入る知らせは最初の描画のあとに届くので、横向きの動画は最初から全画面として扱う
  // (下のメニューの余白が入ると、映像の面が切り替え中に大きさを変え、前の大きさのまま残ることがある)
  val inVideoFullscreen = videoFullscreen || (top == Player && player.isVideo && landscape && !landscapeVideoInline)
  // 縦向きでは選択の操作バーが下のメニューと同じ場所に出るので隠す。横向きは場所がぶつからないので残す
  val showNavBar = top != ScanFolders && !inVideoFullscreen && (landscape || !bottomBarActive.value)
  val navBar = if (showNavBar && !landscape) AppNavBarHeight else 0.dp
  val railWidth by animateDpAsState(if (showNavBar && landscape) AppNavRailWidth else 0.dp, tween(SELECTION_BAR_MS), label = "railWidth")
  // 再生中の曲があれば、簡易プレイヤーのない画面でも同じ高さにする (一覧どうしで位置が動かないよう)。
  // プレイヤー画面では再生ボタンに重なるので下げる
  val snackbarBottom by animateDpAsState(
    targetValue = navBar + if ((player.hasMedia && top != Player) || bottomBarActive.value) 84.dp else 8.dp,
    animationSpec = tween(TRANSITION_MS),
    label = "snackbarBottom",
  )
  val showMini = player.hasMedia && top != Player && top != Equalizer && top != About && top != PrivacyPolicy && top != Licenses && top !is LicenseText && top != ScanFolders && !bottomBarActive.value
  // 84dp = 簡易プレイヤー (高さ64・下8) + 曲どうしの間隔ほどの隙間 (12)
  val bottomPadding = (if (landscape) 0.dp else AppNavBarHeight) + (if (player.hasMedia) 84.dp else 24.dp) + navigationBarHeight()
  fun openPlayerScreen() {
    if (Player in backStack) {
      while (backStack.lastOrNull() != Player) backStack.removeLastOrNull()
    } else {
      backStack.add(Player)
    }
  }
  /** 下のメニューでの移動はフェードにする (場所の切り替えなので、戻る履歴にある画面が左から入ってくるのは不自然) */
  val menuMove = remember { MenuMove() }
  LaunchedEffect(backStack.lastOrNull()) {
    if (menuMove.pending) {
      kotlinx.coroutines.delay(TRANSITION_MS * 2L)
      menuMove.pending = false
    }
  }
  fun navigate(item: NavItem) {
    val key: NavKey = when (item) {
      NavItem.LIBRARY -> Library
      NavItem.EQUALIZER -> Equalizer
      NavItem.SEARCH -> Search
      NavItem.QUEUE -> Queue
    }
    if (backStack.lastOrNull() == key) return
    menuMove.pending = true
    if (key in backStack) {
      while (backStack.lastOrNull() != key) backStack.removeLastOrNull()
    } else {
      backStack.add(key)
    }
  }

  CompositionLocalProvider(
    // 動画の全画面では、アニメーションさせずすぐ0にする (映像の面が切り替え中に大きさを変えると、前の大きさのまま残ることがある)
    LocalRailInset provides (if (inVideoFullscreen) 0.dp else railWidth),
    LocalSnackbarHost provides snackbar,
    LocalBottomBarActive provides bottomBarActive,
    // 読み込み中に「再生中」の印が止まって見えないよう、再生ボタンと同じ値を使う
    LocalIsPlaying provides player.showPause,
    LocalPlaySource provides playSource,
    LocalPlaybackPosition provides playerViewModel::currentPosition,
    LocalShowMessage provides { message: String -> appScope.launch { snackbar.showMessage(message) } },
    LocalShowUndo provides { message: String, onUndo: suspend () -> Unit, onExpire: suspend () -> Unit ->
      appScope.launch {
        var undone = false
        snackbar.showUndo(message, undoLabel) { undone = true }
        if (undone) onUndo() else onExpire()
      }
    },
  ) {
    AudioPermissionGate {
      Box(Modifier.fillMaxSize()) {
        // 検索を開くとすぐキーボードが出るので、直前の画面に簡易プレイヤーがなかったときは、キーボードが出終わるまで出さない
        // (一瞬現れてから隠れるのを避ける。出始めのキーボードは、まだ簡易プレイヤーの位置まで届いていない)
        val density = LocalDensity.current
        val imeTarget = WindowInsets.imeAnimationTarget.getBottom(density)
        val imeNow = WindowInsets.ime.getBottom(density)
        val imeShownFully = imeTarget > 0 && imeNow >= imeTarget
        var searchImeShown by remember { mutableStateOf(false) }
        LaunchedEffect(top, imeShownFully) {
          searchImeShown = top == Search && (searchImeShown || imeShownFully)
        }
        var miniShownBefore by remember { mutableStateOf(false) }
        SideEffect { if (top != Search) miniShownBefore = showMini }
        val searchOpening = top == Search && !miniShownBefore && !searchImeShown
        // 簡易プレイヤーは各画面に置いた共有要素にして、片方の画面にしかないときはその画面と一緒に動かす
        SharedTransitionLayout {
          val miniPlayer: @Composable BoxScope.() -> Unit = {
            if (player.hasMedia) {
              AnimatedVisibility(
                visible = !bottomBarActive.value,
                enter = fadeIn(tween(210, delayMillis = 90)),
                exit = fadeOut(tween(90)),
                modifier = Modifier
                  .align(Alignment.BottomCenter)
                  .navigationBarsPadding()
                  .windowInsetsPadding(WindowInsets.horizontalSafe)
                  .padding(start = railWidth, bottom = (if (landscape) 0.dp else AppNavBarHeight) + 8.dp)
                  .graphicsLayer { alpha = if (searchOpening) 0f else 1f },
              ) {
                MiniPlayer(
                  state = player,
                  onOpen = ::openPlayerScreen,
                  onTogglePlay = playerViewModel::togglePlayPause,
                  modifier = Modifier.sharedElement(
                    rememberSharedContentState(MINI_PLAYER_KEY),
                    animatedVisibilityScope = LocalNavAnimatedContentScope.current,
                  ),
                )
              }
            }
          }
          NavDisplay(
            backStack = backStack,
            onBack = { backStack.removeLastOrNull() },
            entryDecorators = listOf(
              rememberSaveableStateHolderNavEntryDecorator(),
              rememberViewModelStoreNavEntryDecorator(),
            ),
            transitionSpec = { if (menuMove.pending) fadeTransition() else pushTransition() },
            popTransitionSpec = { if (menuMove.pending) fadeTransition() else popTransition() },
            predictivePopTransitionSpec = { popTransition() },
            entryProvider = entryProvider {
              entry<Library> {
                Page(mini = miniPlayer) {
                  LibraryHomeScreen(
                    onOpen = { tab, title ->
                      when (tab) {
                        LibraryTab.QUEUE -> backStack.add(Queue)
                        LibraryTab.RECENTLY_ADDED -> backStack.add(GroupDetail(GroupKind.RECENTLY_ADDED.name, null, title))
                        LibraryTab.RECENTLY_PLAYED -> backStack.add(GroupDetail(GroupKind.RECENTLY_PLAYED.name, null, title))
                        LibraryTab.MOST_PLAYED -> backStack.add(GroupDetail(GroupKind.MOST_PLAYED.name, null, title))
                        else -> backStack.add(Category(tab.name))
                      }
                    },
                    onAbout = { backStack.add(About) },
                    onScanFolders = { backStack.add(ScanFolders) },
                    bottomPadding = bottomPadding,
                  )
                }
              }
              entry<ScanFolders> {
                Page { ScanFoldersScreen(onBack = { backStack.removeLastOrNull() }) }
              }
              entry<About> {
                Page(bottomInset = navBar) {
                  AboutScreen(
                    onBack = { backStack.removeLastOrNull() },
                    onPrivacyPolicy = { backStack.add(PrivacyPolicy) },
                    onLicenses = { backStack.add(Licenses) },
                    updates = updates,
                  )
                }
              }
              entry<PrivacyPolicy> {
                Page(bottomInset = navBar) { PrivacyPolicyScreen(onBack = { backStack.removeLastOrNull() }) }
              }
              entry<Licenses> {
                Page(bottomInset = navBar) {
                  LicensesScreen(onBack = { backStack.removeLastOrNull() }, onOpen = { backStack.add(LicenseText(it.name)) })
                }
              }
              entry<LicenseText> { key ->
                Page(bottomInset = navBar) {
                  LicenseTextScreen(License.valueOf(key.license), onBack = { backStack.removeLastOrNull() })
                }
              }
              entry<Category> { key ->
                Page(mini = miniPlayer) {
                  CategoryScreen(
                    category = LibraryTab.valueOf(key.name),
                    playingMediaStoreId = player.mediaStoreId,
                    actions = actions,
                    onOpenGroup = { kind, k, title -> backStack.add(groupKey(kind, k, title)) },
                    onBack = { backStack.removeLastOrNull() },
                    playlists = { padding ->
                      PlaylistsTab(onOpen = { id, _ -> backStack.add(PlaylistDetail(id)) }, actions = actions, bottomPadding = padding)
                    },
                    bottomPadding = bottomPadding,
                    onScanFolders = { backStack.add(ScanFolders) },
                  )
                }
              }
              entry<PlaylistDetail> { key ->
                Page(mini = miniPlayer) {
                  PlaylistDetailScreen(
                    playlistId = key.id,
                    playingMediaStoreId = player.mediaStoreId,
                    actions = actions,
                    onBack = { backStack.removeLastOrNull() },
                    bottomPadding = bottomPadding,
                  )
                }
              }
              entry<ArtistDetail> { key ->
                Page(mini = miniPlayer) {
                  ArtistDetailScreen(
                    key = key,
                    actions = actions,
                    // アーティストの「すべての曲」も曲の一覧で開くので、`groupKey` を通さない
                    onOpenGroup = { kind, k, title -> backStack.add(GroupDetail(kind.name, k, title)) },
                    onBack = { backStack.removeLastOrNull() },
                    bottomPadding = bottomPadding,
                  )
                }
              }
              entry<GroupDetail> { key ->
                Page(mini = miniPlayer) {
                  GroupDetailScreen(
                    key = key,
                    playingMediaStoreId = player.mediaStoreId,
                    actions = actions,
                    onBack = { backStack.removeLastOrNull() },
                    bottomPadding = bottomPadding,
                  )
                }
              }
              entry<Search> {
                Page(mini = miniPlayer) {
                  SearchScreen(
                    playingMediaStoreId = player.mediaStoreId,
                    actions = actions,
                    onBack = { backStack.removeLastOrNull() },
                    bottomPadding = bottomPadding,
                  )
                }
              }
              entry<Equalizer> {
                Page(bottomInset = navBar) {
                  EqualizerScreen(onBack = { backStack.removeLastOrNull() })
                }
              }
              entry<Queue> {
                Page(mini = miniPlayer) {
                  QueueScreen(onBack = { backStack.removeLastOrNull() }, onOpenPlayer = ::openPlayerScreen, bottomPadding = bottomPadding)
                }
              }
              entry<Player> {
                Page(bottomInset = navBar, horizontalInsets = false) {
                  PlayerScreen(
                    state = player,
                    sourceTitle = playSource?.title,
                    onClose = { backStack.removeLastOrNull() },
                    onOpenQueue = { backStack.add(Queue) },
                    onOpenSource = {
                      // 一覧が戻る履歴にあるかどうかで左右の向きが変わるので、フェードで移る
                      menuMove.pending = true
                      val destination = sourceDestination(playSource)
                      if (destination == null) {
                        backStack.add(Queue)
                      } else {
                        backStack.removeLastOrNull()
                        if (backStack.lastOrNull() != destination) backStack.add(destination)
                      }
                    },
                    onTogglePlay = playerViewModel::togglePlayPause,
                    onNext = playerViewModel::next,
                    onPrevious = playerViewModel::previous,
                    onSwipePrevious = playerViewModel::previousTrack,
                    onSeek = playerViewModel::seekTo,
                    onToggleShuffle = playerViewModel::toggleShuffle,
                    onCycleRepeat = playerViewModel::cycleRepeat,
                    sleep = sleep,
                    onSetSleep = playerViewModel::setSleepTimer,
                    onSetSpeed = playerViewModel::setSpeed,
                    onAttachVideo = playerViewModel::attachVideo,
                    onDetachVideo = playerViewModel::detachVideo,
                    onFullscreenChange = { videoFullscreen = it },
                    landscapeInline = landscapeVideoInline,
                    onLandscapeInlineChange = { landscapeVideoInline = it },
                    videoReady = videoFrame.mediaId != null && videoFrame.mediaId == player.mediaId,
                    videoAspect = if (videoFrame.mediaId != null && videoFrame.mediaId == player.mediaId) videoFrame.aspect else 0f,
                    lyrics = lyrics.forMedia(player.mediaId),
                  )
                }
              }
            },
          )
        }
        val navSelected = when (top) {
          Equalizer -> NavItem.EQUALIZER
          Search -> NavItem.SEARCH
          Queue -> NavItem.QUEUE
          Player -> null
          else -> NavItem.LIBRARY
        }
        // `showNavBar` は条件で組み立てを変えず、`visible` で切り替える (組み立てごと消すと、アニメーションせずに消えて現れる)
        if (landscape) {
          AnimatedVisibility(
            visible = showNavBar,
            modifier = Modifier.align(Alignment.CenterStart),
            enter = slideInHorizontally(tween(SELECTION_BAR_MS)) { -it } + fadeIn(tween(SELECTION_BAR_MS)),
            exit = slideOutHorizontally(tween(SELECTION_BAR_MS)) { -it } + fadeOut(tween(SELECTION_BAR_MS)),
          ) {
            AppNavRail(selected = navSelected, onSelect = ::navigate)
          }
        } else {
          AnimatedVisibility(
            visible = showNavBar,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(SELECTION_BAR_MS)) { it } + fadeIn(tween(SELECTION_BAR_MS)),
            exit = slideOutVertically(tween(SELECTION_BAR_MS)) { it } + fadeOut(tween(SELECTION_BAR_MS)),
          ) {
            AppNavBar(selected = navSelected, onSelect = ::navigate)
          }
        }
        pendingAdd?.let { tracks ->
          AddToPlaylistSheet(
            tracks = tracks,
            onDismiss = { pendingAdd = null },
            onMessage = { message -> appScope.launch { snackbar.showMessage(message) } },
          )
        }
        val scanning by libraryViewModel.scanning.collectAsStateWithLifecycle()
        if (scanning) {
          LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().height(4.dp))
        }
        SnackbarHost(
          hostState = snackbar,
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(start = railWidth)
            .padding(bottom = snackbarBottom),
        )
      }
    }
  }
}

private const val TRANSITION_MS = 300

private fun pushTransition(): ContentTransform =
  slideInHorizontally(tween(TRANSITION_MS)) { it } togetherWith slideOutHorizontally(tween(TRANSITION_MS)) { -it / 4 }

/** Materialのfade through */
private fun fadeTransition(): ContentTransform =
  fadeIn(tween(210, delayMillis = 90)) togetherWith fadeOut(tween(90))

/** 切り替えの指定は1回の移動で何度も問い合わせられるので、読んでも消さず、切り替えが終わる頃に消す */
private class MenuMove {
  var pending = false
}

/** 戻る先の画面を奥に置き、上の画面だけが右へ抜けていくようにする */
private fun popTransition(): ContentTransform =
  (slideInHorizontally(tween(TRANSITION_MS)) { -it / 4 } togetherWith slideOutHorizontally(tween(TRANSITION_MS)) { it })
    .apply { targetContentZIndex = -1f }

/** 切り替え中に下の画面が透けないよう、画面ごとに背景を塗る */
@Composable
private fun Page(
  bottomInset: Dp = 0.dp,
  mini: (@Composable BoxScope.() -> Unit)? = null,
  /**
   * falseなら左右のインセットを中身に任せる (切り欠きの下まで背景を広げる画面用)。
   * 縦のメニューが出ている間は、メニューの背景が切り欠きの下を塗るので、それでも当てる
   */
  horizontalInsets: Boolean = true,
  content: @Composable () -> Unit,
) {
  val rail = LocalRailInset.current
  Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    // 余白の有無で組み立てを変えない (変えると、中の画面の状態が捨てられる)
    Box(
      Modifier.fillMaxSize()
        .then(if (horizontalInsets || rail > 0.dp) Modifier.windowInsetsPadding(WindowInsets.horizontalSafe) else Modifier)
        .padding(start = rail)
        .padding(bottom = bottomInset)
        .then(if (bottomInset > 0.dp) Modifier.navigationBarsPadding() else Modifier),
    ) { content() }
    mini?.invoke(this)
  }
}

private val LocalRailInset = compositionLocalOf { 0.dp }

private const val MINI_PLAYER_KEY = "mini_player"

private fun groupKey(kind: GroupKind, key: String?, title: String): NavKey =
  if (kind == GroupKind.ARTIST) ArtistDetail(key, title) else GroupDetail(kind.name, key, title)

/**
 * キーの形はPlaySource側が決めている: "tracks"、"playlist:ID"、"group:種類:キー"。
 * キーが無い一覧は、キーの部分が"null"になる
 */
internal fun sourceDestination(source: PlaySource?): NavKey? {
  val key = source?.key ?: return null
  return when {
    key == "tracks" -> Category(LibraryTab.TRACKS.name)
    key.startsWith("playlist:") -> key.removePrefix("playlist:").toLongOrNull()?.let(::PlaylistDetail)
    key.startsWith("group:") -> {
      val parts = key.split(':', limit = 3)
      val kind = GroupKind.entries.firstOrNull { it.name == parts.getOrNull(1) }
      if (parts.size == 3 && kind != null) groupKey(kind, parts[2].takeIf { it != "null" }, source.title.orEmpty()) else null
    }
    else -> null
  }
}
