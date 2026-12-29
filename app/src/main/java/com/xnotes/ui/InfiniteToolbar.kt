package com.xnotes.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolbarItem
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.toComposeColor

/** Which tool a toolbar item arms, for the items that are simply a tool button. */
private val CANVAS_TOOL_OF: Map<ToolbarItem, Tool> = mapOf(
    ToolbarItem.PEN to Tool.PEN,
    ToolbarItem.DASHED to Tool.DASHED,
    ToolbarItem.CALLIGRAPHY to Tool.CALLIGRAPHY,
    ToolbarItem.SPEED to Tool.SPEED,
    ToolbarItem.TAPER to Tool.TAPER,
    ToolbarItem.HIGHLIGHTER to Tool.HIGHLIGHTER,
    ToolbarItem.ERASER to Tool.ERASER,
    ToolbarItem.PAN to Tool.PAN,
    ToolbarItem.LASSO to Tool.LASSO,
    ToolbarItem.SHAPE to Tool.SHAPE,
    ToolbarItem.TAPE to Tool.TAPE,
)

/**
 * The infinite canvas's chrome. A separate bar from the paged [Toolbar] because most of that one
 * addresses pages, viewing modes, pagination and text, none of which exist here; but it is built
 * from the same pieces, so the two look like one app rather than two.
 *
 * It draws from its own [com.xnotes.core.tools.ToolbarLayout], arranged in Preferences exactly as
 * the paged bar is. Its own, not the paged one: page navigation means nothing here and a waypoint
 * means nothing there, so the two layouts hold different items and are stored apart.
 */
@Composable
fun InfiniteToolbar(
    editor: InfiniteEditor,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onOpenBackstage: () -> Unit,
    onInsertImage: () -> Unit = {},
    onClosePane: (() -> Unit)? = null,
    onInsertAudio: () -> Unit = {},
    onRecordAudio: () -> Unit = {},
    onTakePhoto: () -> Unit = {},
    tabs: OpenTabs? = null,
) {
    // The stroke tools use the same designed drawables the paged toolbar does, so a pen looks like
    // a pen on either canvas rather than like a generic glyph.
    val toolIcons: Map<Tool, ImageVector> = mapOf(
        Tool.PEN to ImageVector.vectorResource(R.drawable.ic_stroke_regular),
        Tool.DASHED to ImageVector.vectorResource(R.drawable.ic_stroke_dashed),
        Tool.CALLIGRAPHY to ImageVector.vectorResource(R.drawable.ic_stroke_calligraphy),
        Tool.SPEED to ImageVector.vectorResource(R.drawable.ic_stroke_speed),
        Tool.TAPER to ImageVector.vectorResource(R.drawable.ic_stroke_taper),
        Tool.HIGHLIGHTER to ImageVector.vectorResource(R.drawable.ic_stroke_highlighter),
        Tool.PAN to XnotesIcons.pan,
        Tool.ERASER to XnotesIcons.eraser,
        Tool.SHAPE to XnotesIcons.shape,
        Tool.LASSO to XnotesIcons.lasso,
        Tool.TAPE to XnotesIcons.tape,
    )
    var eraserOpen by remember { mutableStateOf(false) }
    var shapeOpen by remember { mutableStateOf(false) }
    var penOpen by remember { mutableStateOf<Tool?>(null) }
    var selectOpen by remember { mutableStateOf(false) }
    var lassoOpen by remember { mutableStateOf(false) }
    var tapeOpen by remember { mutableStateOf(false) }
    // Which swatch has the colour picker open, as on the paged bar: tapping the armed swatch again
    // opens it, so the five colours are both the ink and the way to change it.
    var switcherIndex by remember { mutableStateOf<Int?>(null) }

    // Pinned outside the scrolling strip, so closing a split pane is always one tap away.
    ToolbarFrame(
        trailing = {
            onClosePane?.let {
                ClosePaneButton(it)
                BarEndGap()
            }
        },
    ) {
        val sections = editor.toolbarLayout.visibleSections
        sections.forEachIndexed { index, section ->
            if (index > 0) Separator()
            for (entry in section.visibleEntries) {
                when (val item = entry.item) {
                    ToolbarItem.HOME -> HomeWithBatteryRing(onOpenBackstage)

                    in CANVAS_TOOL_OF -> {
                        val tool = CANVAS_TOOL_OF.getValue(item)
                        val icon = toolIcons[tool]
                        if (icon != null) {
                            Box {
                                // Tapping the armed tool again opens its settings, as the paged bar does.
                                val armed = editor.tool == tool
                                val configurable = tool.isStroke || tool == Tool.ERASER || tool == Tool.SHAPE || tool == Tool.LASSO || tool == Tool.TAPE
                                val penColor = if (tool.isStroke) {
                                    val rgba = editor.toolConfig(tool).colorOverride
                                        ?: editor.toolbarColors.getOrNull(editor.activeColorIndex)
                                    rgba?.toComposeColor()
                                } else null
                                ToolbarIcon(
                                    icon,
                                    stringResource(tool.labelRes),
                                    active = armed,
                                    hint = if (armed && configurable) stringResource(R.string.tip_tap_for_settings) else null,
                                    tintOverride = penColor,
                                ) {
                                    when {
                                        tool == Tool.ERASER && editor.tool == tool -> eraserOpen = true
                                        tool == Tool.SHAPE && editor.tool == tool -> shapeOpen = true
                                        tool == Tool.LASSO && editor.tool == tool -> lassoOpen = true
                                        tool == Tool.TAPE && editor.tool == tool -> tapeOpen = true
                                        tool.isStroke && editor.tool == tool -> penOpen = tool
                                        else -> editor.armTool(tool)
                                    }
                                }
                                // The very popups the paged toolbar opens, not lookalikes: same
                                // controls, same wording, same ranges, and they cannot drift apart.
                                if (tool == Tool.ERASER && eraserOpen) EraserConfigPopup(editor) { eraserOpen = false }
                                if (tool == Tool.SHAPE && shapeOpen) ShapeConfigPopup(editor) { shapeOpen = false }
                                if (tool == Tool.LASSO && lassoOpen) LassoConfigPopup(editor) { lassoOpen = false }
                                if (tool == Tool.TAPE && tapeOpen) TapeConfigPopup(editor) { tapeOpen = false }
                                if (penOpen == tool) ToolConfigPopup(editor, tool) { penOpen = null }
                            }
                        }
                    }

                    ToolbarItem.WAND -> ToolbarIcon(
                        XnotesIcons.magicWand,
                        stringResource(R.string.tool_wand),
                        active = editor.wandEnabled,
                    ) { editor.toggleWand() }

                    ToolbarItem.IMAGE -> InsertButton(
                        owner = editor,
                        imageRows = listOf(
                            InsertRow(XnotesIcons.image, stringResource(R.string.insert_image_ellipsis)) { onInsertImage() },
                            InsertRow(XnotesIcons.camera, stringResource(R.string.take_photo)) { onTakePhoto() },
                        ),
                        onAudioFromFile = onInsertAudio,
                        onRecord = onRecordAudio,
                    )

                    ToolbarItem.COLORS -> {
                        val armedTool = editor.tool
                        val specialColor = if (armedTool.isStroke) editor.toolConfig(armedTool).colorOverride else null
                        if (specialColor != null) {
                            val specialDots = editor.hostRecentSpecialColors.take(3)
                            specialDots.forEachIndexed { i, color ->
                                val isActive = color == specialColor
                                Box {
                                    Swatch(color.toComposeColor(), active = isActive, drag = editor, ink = color) {
                                        if (isActive) {
                                            switcherIndex = i
                                        } else {
                                            editor.updateToolConfig(armedTool, editor.toolConfig(armedTool).copy(colorOverride = color))
                                            editor.rememberSpecialColor(color)
                                        }
                                    }
                                    if (switcherIndex == i) {
                                        CombinedColorPickerPopup(
                                            initial = specialColor,
                                            recents = editor.hostRecentSpecialColors,
                                            onDismiss = { switcherIndex = null },
                                            onPick = { picked ->
                                                editor.updateToolConfig(armedTool, editor.toolConfig(armedTool).copy(colorOverride = picked))
                                                editor.rememberSpecialColor(picked)
                                            },
                                        )
                                    }
                                }
                            }
                        } else {
                            val activeInk = editor.toolbarColors.getOrNull(editor.activeColorIndex)
                            val defaultDots = editor.hostRecentColors.take(3)
                            defaultDots.forEachIndexed { i, color ->
                                val isActive = color == activeInk
                                Box {
                                    Swatch(color.toComposeColor(), active = isActive, drag = editor, ink = color) {
                                        if (isActive) {
                                            switcherIndex = i
                                        } else {
                                            editor.setSwatchColor(editor.activeColorIndex, color)
                                            editor.rememberRecentColor(color)
                                        }
                                    }
                                    if (switcherIndex == i) ColorSwitcherPopup(editor, editor.activeColorIndex) { switcherIndex = null }
                                }
                            }
                        }
                    }

                    ToolbarItem.UNDO ->
                        ToolbarIcon(XnotesIcons.undo, stringResource(R.string.undo), enabled = editor.canUndo, shortcut = Keys.UNDO) { editor.undo() }
                    ToolbarItem.REDO ->
                        ToolbarIcon(XnotesIcons.redo, stringResource(R.string.redo), enabled = editor.canRedo, shortcut = Keys.REDO) { editor.redo() }

                    // Everything else belongs to the paged bar; a canvas layout never holds one.
                    else -> Unit
                }
            }
        }
        if (sections.isNotEmpty()) Separator()
        CanvasSettingsButton(editor, fullscreen, onToggleFullscreen, tabs)

        if (!LocalBar.current.vertical) editor.renderFailure?.let {
            Separator()
            Label(stringResource(R.string.gl_unavailable))
        }
        if (!LocalBar.current.vertical && editor.outOfMemory) {
            Separator()
            Label(stringResource(R.string.canvas_out_of_memory))
        }
        Spacer(Modifier.padding(horizontal = 2.dp))
    }
}
