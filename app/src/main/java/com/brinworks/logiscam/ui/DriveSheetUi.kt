package com.brinworks.logiscam.ui

import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.brinworks.logiscam.R
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.DriveFolder
import com.brinworks.logiscam.core.DriveFolderPolicy
import com.brinworks.logiscam.core.DriveSettings
import com.brinworks.logiscam.core.DriveSubfolderMode
import java.time.ZoneId

/**
 * v0.9.0: 구글 드라이브 연동 시트(sheet_drive)에 보여 줄 화면 상태입니다.
 *
 * - [configured] OAuth 클라이언트 ID 등록 여부(비어 있으면 설정 안내만 보여 줍니다)
 * - [connected]/[accountEmail] 로그인 연결 상태
 * - [folders] 앱이 만든 드라이브 폴더 목록(drive.file 범위)
 * - [waitingCount]/[failedCount] 업로드 대기·실패 건수
 */
data class DriveSheetState(
    val configured: Boolean,
    val connected: Boolean,
    val accountEmail: String?,
    val settings: DriveSettings,
    val waitingCount: Int,
    val failedCount: Int,
    val folders: List<DriveFolder> = emptyList(),
    val syncing: Boolean = false,
    val lastError: String? = null
)

/**
 * v0.9.0 구글 드라이브 연동 시트를 칠하고 클릭을 연결합니다.
 * 실제 로그인·폴더 조회·업로드는 MainActivity가 맡고, 이 객체는 화면 표시와 콜백만 다룹니다.
 */
object DriveSheetUi {

    private val SUBFOLDERS: List<Pair<Int, DriveSubfolderMode>> = listOf(
        R.id.btnDriveSubSite to DriveSubfolderMode.SITE,
        R.id.btnDriveSubDate to DriveSubfolderMode.DATE,
        R.id.btnDriveSubSingle to DriveSubfolderMode.SINGLE
    )

    fun bind(
        view: View,
        language: AppLanguage,
        stateProvider: () -> DriveSheetState,
        onSignIn: () -> Unit,
        onDisconnect: () -> Unit,
        onPickFolder: (DriveFolder) -> Unit,
        onRequestNewFolder: () -> Unit,
        onRefreshFolders: () -> Unit,
        onSettings: (DriveSettings) -> Unit,
        onSyncNow: () -> Unit,
        onClose: () -> Unit,
        nowMs: () -> Long = System::currentTimeMillis
    ) {
        view.findViewById<View>(R.id.btnDriveClose).setOnClickListener { onClose() }
        view.findViewById<View>(R.id.btnDriveSignIn).setOnClickListener { onSignIn() }
        view.findViewById<View>(R.id.btnDriveDisconnect).setOnClickListener { onDisconnect() }
        view.findViewById<View>(R.id.btnDriveNewFolder).setOnClickListener { onRequestNewFolder() }
        view.findViewById<View>(R.id.btnDriveRefreshFolders).setOnClickListener { onRefreshFolders() }
        view.findViewById<View>(R.id.btnDriveSyncNow).setOnClickListener { onSyncNow() }

        for ((id, mode) in SUBFOLDERS) {
            view.findViewById<View>(id).setOnClickListener {
                val current = stateProvider().settings
                if (current.subfolderMode == mode) return@setOnClickListener
                onSettings(current.copy(subfolderMode = mode))
            }
        }

        val swWifi = view.findViewById<SwitchCompat>(R.id.swDriveWifi)
        val wifiListener = CompoundButton.OnCheckedChangeListener { _, checked ->
            val current = stateProvider().settings
            if (current.wifiOnly == checked) return@OnCheckedChangeListener
            onSettings(current.copy(wifiOnly = checked))
        }
        @Suppress("UNCHECKED_CAST")
        swWifi.tag = wifiListener
        swWifi.setOnCheckedChangeListener(wifiListener)
        view.findViewById<View>(R.id.rowDriveWifi).setOnClickListener { swWifi.toggle() }

        val swAuto = view.findViewById<SwitchCompat>(R.id.swDriveAuto)
        val autoListener = CompoundButton.OnCheckedChangeListener { _, checked ->
            val current = stateProvider().settings
            if (current.autoBackup == checked) return@OnCheckedChangeListener
            onSettings(current.copy(autoBackup = checked))
        }
        @Suppress("UNCHECKED_CAST")
        swAuto.tag = autoListener
        swAuto.setOnCheckedChangeListener(autoListener)
        view.findViewById<View>(R.id.rowDriveAuto).setOnClickListener { swAuto.toggle() }

        render(view, stateProvider(), language, nowMs(), onPickFolder)
    }

    /** 현재 상태에 맞춰 글자·버튼·칩·스위치·폴더 목록을 다시 칠합니다(상태 콜백은 부르지 않습니다). */
    fun render(
        view: View,
        state: DriveSheetState,
        language: AppLanguage,
        nowMs: Long,
        onPickFolder: ((DriveFolder) -> Unit)? = null
    ) {
        val ctx = view.context
        val rootLabel = ctx.getString(R.string.drive_folder_root)

        // 연결 상태
        val status = view.findViewById<TextView>(R.id.tvDriveStatus)
        status.text = if (state.connected) {
            ctx.getString(R.string.drive_status_connected, state.accountEmail.orEmpty())
        } else {
            ctx.getString(R.string.drive_status_disconnected)
        }
        status.setTextColor(
            ContextCompat.getColor(ctx, if (state.connected) R.color.ok else R.color.text2)
        )

        // 클라이언트 ID 미등록 안내
        val notice = view.findViewById<View>(R.id.driveConfigNoticeCard)
        notice.visibility = if (state.configured) View.GONE else View.VISIBLE

        // 로그인/연결 해제 버튼
        view.findViewById<View>(R.id.btnDriveSignIn).visibility =
            if (state.configured && !state.connected) View.VISIBLE else View.GONE
        view.findViewById<View>(R.id.btnDriveDisconnect).visibility =
            if (state.connected) View.VISIBLE else View.GONE

        // 저장 폴더
        val folderName = when {
            state.settings.folderId == DriveFolderPolicy.ROOT_FOLDER_ID && state.settings.folderName.isBlank() -> rootLabel
            state.settings.folderName.isBlank() -> rootLabel
            else -> state.settings.folderName
        }
        view.findViewById<TextView>(R.id.tvDriveFolder).text = folderName
        val zone = ZoneId.systemDefault()
        view.findViewById<TextView>(R.id.tvDriveFolderPath).text =
            DriveFolderPolicy.displayPath(rootLabel, state.settings, nowMs, zone, sampleSiteName(language))

        // 폴더 목록(내 드라이브 + 앱이 만든 폴더)
        val container = view.findViewById<LinearLayout>(R.id.containerDriveFolders)
        container.removeAllViews()
        val rows = listOf(DriveFolder(DriveFolderPolicy.ROOT_FOLDER_ID, rootLabel)) + state.folders
        for (folder in rows) {
            val selected = folder.id == state.settings.folderId
            val row = TextView(ctx).apply {
                text = folder.name
                textSize = 12f
                gravity = Gravity.CENTER_VERTICAL
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(dp(ctx, 14), 0, dp(ctx, 14), 0)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(ctx, 38)
                ).apply { topMargin = dp(ctx, 6) }
                if (selected) {
                    setBackgroundResource(R.drawable.bg_chip_active)
                    setTextColor(ContextCompat.getColor(ctx, R.color.white))
                    typeface = Typeface.create("sans-serif", Typeface.BOLD)
                } else {
                    setBackgroundResource(R.drawable.bg_chip)
                    setTextColor(ContextCompat.getColor(ctx, R.color.text2))
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                }
                setOnClickListener { onPickFolder?.invoke(folder) }
            }
            container.addView(row)
        }
        // 테스트에서 고른 폴더 ID를 바로 읽을 수 있게 tag 에 남겨 둡니다.
        container.tag = state.settings.folderId

        view.findViewById<View>(R.id.btnDriveNewFolder).visibility =
            if (state.connected) View.VISIBLE else View.GONE
        view.findViewById<View>(R.id.btnDriveRefreshFolders).visibility =
            if (state.connected) View.VISIBLE else View.GONE

        // 하위 정리 칩
        for ((id, mode) in SUBFOLDERS) {
            styleChip(view.findViewById<TextView>(id), selected = mode == state.settings.subfolderMode, ctx = ctx)
        }

        // 스위치
        setSwitch(view.findViewById(R.id.swDriveWifi), state.settings.wifiOnly)
        setSwitch(view.findViewById(R.id.swDriveAuto), state.settings.autoBackup)

        // 대기열
        view.findViewById<TextView>(R.id.tvDriveQueue).text =
            ctx.getString(R.string.drive_queue_counts, state.waitingCount, state.failedCount)
        val lastError = view.findViewById<TextView>(R.id.tvDriveLastError)
        if (state.lastError.isNullOrBlank()) {
            lastError.visibility = View.GONE
        } else {
            lastError.visibility = View.VISIBLE
            lastError.text = ctx.getString(R.string.drive_last_error, state.lastError)
        }

        // 지금 동기화
        val syncButton = view.findViewById<TextView>(R.id.btnDriveSyncNow)
        syncButton.text = ctx.getString(if (state.syncing) R.string.drive_sync_running else R.string.drive_sync_now)
        syncButton.isEnabled = state.configured && state.connected && !state.syncing
        syncButton.alpha = if (syncButton.isEnabled) 1f else 0.45f
    }

    private fun setSwitch(sw: SwitchCompat, on: Boolean) {
        if (sw.isChecked != on) {
            val listener = sw.tag as? CompoundButton.OnCheckedChangeListener
            sw.setOnCheckedChangeListener(null)
            sw.isChecked = on
            sw.setOnCheckedChangeListener(listener)
        }
    }

    private fun styleChip(button: TextView, selected: Boolean, ctx: android.content.Context) {
        if (selected) {
            button.setBackgroundResource(R.drawable.bg_chip_active)
            button.setTextColor(ContextCompat.getColor(ctx, R.color.white))
            button.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        } else {
            button.setBackgroundResource(R.drawable.bg_chip)
            button.setTextColor(ContextCompat.getColor(ctx, R.color.text2))
            button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        }
    }

    private fun dp(ctx: android.content.Context, value: Int): Int =
        (value * ctx.resources.displayMetrics.density).toInt()

    /** 경로 미리보기에 쓰는 예시 현장명(앱 언어에 맞춘 한 단어). */
    private fun sampleSiteName(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> "도립리 창고"
        AppLanguage.ENGLISH -> "Warehouse A"
        AppLanguage.CHINESE -> "仓库A"
        AppLanguage.MONGOLIAN -> "Агуулах A"
    }
}
