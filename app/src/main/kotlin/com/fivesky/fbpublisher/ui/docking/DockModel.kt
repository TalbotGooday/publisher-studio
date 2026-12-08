package com.fivesky.fbpublisher.ui.docking

import com.fivesky.fbpublisher.i18n.str
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.serialization.Serializable

/** Геометрична зона reusable docking workspace. */
@Serializable
enum class DockSide(private val text: () -> String) {
    LEFT({ str("dock.left") }),
    RIGHT({ str("dock.right") }),
    TOP({ str("dock.top") }),
    BOTTOM({ str("dock.bottom") }),
    CENTER({ str("dock.center") });

    val label get() = text()

    val isVerticalStrip get() = this == LEFT || this == RIGHT

    /** Частка хоста, яку край займає, поки його межу не рухали. */
    val defaultShare get() = if (isVerticalStrip) .21f else if (this == CENTER) .36f else .23f
}

@Serializable
enum class CornerOwner(private val text: () -> String) {
    HORIZONTAL({ str("dock.horizontal") }),
    VERTICAL({ str("dock.vertical") });

    val label get() = text()
}

internal enum class DockCorner(private val text: () -> String) {
    TOP_LEFT({ str("dock.top_left") }),
    TOP_RIGHT({ str("dock.top_right") }),
    BOTTOM_LEFT({ str("dock.bottom_left") }),
    BOTTOM_RIGHT({ str("dock.bottom_right") });

    val label get() = text()
}

@Serializable
data class DockCornerOwnership(
    val topLeft: CornerOwner = CornerOwner.HORIZONTAL,
    val topRight: CornerOwner = CornerOwner.HORIZONTAL,
    val bottomLeft: CornerOwner = CornerOwner.HORIZONTAL,
    val bottomRight: CornerOwner = CornerOwner.HORIZONTAL,
) {
    internal fun owner(corner: DockCorner) = when (corner) {
        DockCorner.TOP_LEFT -> topLeft
        DockCorner.TOP_RIGHT -> topRight
        DockCorner.BOTTOM_LEFT -> bottomLeft
        DockCorner.BOTTOM_RIGHT -> bottomRight
    }

    internal fun toggled(corner: DockCorner) = when (corner) {
        DockCorner.TOP_LEFT -> copy(topLeft = topLeft.toggled())
        DockCorner.TOP_RIGHT -> copy(topRight = topRight.toggled())
        DockCorner.BOTTOM_LEFT -> copy(bottomLeft = bottomLeft.toggled())
        DockCorner.BOTTOM_RIGHT -> copy(bottomRight = bottomRight.toggled())
    }
}

private fun CornerOwner.toggled() = when (this) {
    CornerOwner.HORIZONTAL -> CornerOwner.VERTICAL
    CornerOwner.VERTICAL -> CornerOwner.HORIZONTAL
}

/**
 * Compile-time id панелі. Кожен workspace реалізує його власним enum; persisted формат зберігає
 * лише стабільне [value], без class lookup, reflection чи реєстрації за рядком.
 */
internal interface DockPanelId {
    val value: String
}

/** Єдині обмеження панелі, які виконують і модель, і UI host. */
@Stable
internal data class DockPanelPolicy(
    val allowedSides: Set<DockSide> = DockSide.entries.toSet(),
    val movable: Boolean = true,
    val closable: Boolean = true,
    val floatable: Boolean = movable,
) {
    /** Висувна панель — те саме «прибрати із зони», тож і вимоги ті самі, що до переїзду й закриття. */
    val canSheet get() = movable && closable

    init {
        require(allowedSides.isNotEmpty()) { "Dock panel must allow at least one side" }
        require(movable || !floatable) { "A fixed dock panel cannot be floatable" }
    }
}

/** Абсолютна підлога краю в dp: вужчий блок не читається на жодному екрані. */
internal const val dockMinSize = 96f
internal const val dockMinShare = .06f
internal const val dockMaxShare = .6f
internal const val dockSideCapacity = 6

/**
 * Розкладки до переходу на частки тримали dp, дібрані під типовий 1440×900 робочий стіл. Частка
 * ніколи не буває більшою за 1, тож будь-яке більше число — саме такий старий запис: власні
 * розкладки, серверні стандартні профілі й експортовані файли читаються далі, а перший же рух межі
 * перезаписує їх часткою.
 * ponytail: константи прибрати, коли старих записів у полі не лишиться.
 */
private const val dockLegacyWidth = 1440f
private const val dockLegacyHeight = 900f
private const val dockMinStackShare = 0.12f

@Serializable
data class DockPlacement(
    val side: DockSide,
    val order: Int = 0,
    val weight: Float = 1f,
    val hidden: Boolean = false,
    val floating: Boolean = false,
    /** Блок закріплено: місце зафіксоване, кнопки закриття немає, шапка стискається. */
    val pinned: Boolean = false,
    /**
     * Блок живе не в зоні, а у висувній панелі справа (замість діалогу): кнопка у стрічці чи дія
     * екрана висуває його поверх усього, а на робочій зоні він місця не займає.
     */
    val sheet: Boolean = false,
    val x: Float = 120f,
    val y: Float = 96f,
    val width: Float = 360f,
    val height: Float = 280f,
)

/** Serializable layout одного host. Невідомі/нові панелі не потребують runtime-реєстрації. */
@Serializable
data class DockWorkspaceLayout(
    val panels: Map<String, DockPlacement> = emptyMap(),
    /**
     * Частка відповідного виміру хоста на кожен край (0..1), а не dp: та сама розкладка має
     * лишатися тією самою і на 15", і на 17" екрані, а не розповзатися разом із роздільністю.
     */
    val sizes: Map<DockSide, Float> = emptyMap(),
    val collapsed: Set<DockSide> = emptySet(),
    val cornerOwnership: DockCornerOwnership = DockCornerOwnership(),
    /**
     * Панелі, чию кнопку користувач лишив у стрічці каталогу. Це про кнопку, не про панель:
     * закрита панель зі своєю кнопкою в стрічці — рівно те, чим стрічка й була до каталогу під «…».
     */
    val railButtons: Set<String> = emptySet(),
    /** Профіль, із якого розкладка походить: під його id запам'ятовуються розміри (див. [withProfileGeometry]). */
    val profile: String? = null,
    val schemaVersion: Int = DOCK_WORKSPACE_SCHEMA_VERSION,
) {
    fun shareOf(side: DockSide): Float {
        val stored = sizes[side] ?: return side.defaultShare
        val reference = if (side.isVerticalStrip) dockLegacyWidth else dockLegacyHeight
        return (if (stored > 1f) stored / reference else stored).coerceIn(dockMinShare, dockMaxShare)
    }

    /** Край у dp для хоста, чий відповідний вимір дорівнює [containerDp]. */
    fun sizeOf(side: DockSide, containerDp: Float) =
        (shareOf(side) * containerDp).coerceIn(dockMinSize.coerceAtMost(containerDp), containerDp.coerceAtLeast(0f))
    fun with(id: String, placement: DockPlacement) = copy(panels = panels + (id to placement))
    fun resized(side: DockSide, share: Float) =
        copy(sizes = sizes + (side to share.coerceIn(dockMinShare, dockMaxShare)))
    fun isCollapsed(side: DockSide) = side in collapsed

    /**
     * Чи стоїть панель на робочій зоні (а не схована у стрічку). Дефолт мусить збігатися з
     * [resolveDock]: про невідому розкладці панель вирішує її ж `spec.opened`. Потрібно тим, хто
     * піднімає важкий стан ПОЗА каркасом — робочі простори кастингу й матеріалів обгортають
     * `DockHost`, тож самі про видимість своїх панелей дізнатися не можуть.
     */
    internal fun isPanelOpen(id: DockPanelId, openedByDefault: Boolean = false) =
        panels[id.value]?.hidden?.not() ?: openedByDefault
    fun collapseToggled(side: DockSide) =
        copy(collapsed = if (isCollapsed(side)) collapsed - side else collapsed + side)
    fun expanded(side: DockSide) = if (isCollapsed(side)) copy(collapsed = collapsed - side) else this
    internal fun cornerToggled(corner: DockCorner) = copy(cornerOwnership = cornerOwnership.toggled(corner))
    internal fun railButtonToggled(id: String) =
        copy(railButtons = if (id in railButtons) railButtons - id else railButtons + id)

    /**
     * Сховати панель її ж кнопкою — не привід прибрати кнопку: інакше єдиний шлях повернути панель
     * зникав би разом із нею, і довелося б лізти в каталог по щойно закрите.
     */
    internal fun railButtonPinned(id: String) = copy(railButtons = railButtons + id)

    /**
     * Профіль приносить із собою і свій набір кнопок — ті панелі, які він відкриває. Вимкнена
     * потім панель профілю лишається кнопкою у стрічці, лише світлішою: профіль — це набір
     * інструментів під рукою, а не разова розстановка вікон.
     */
    internal fun asAppliedProfile(id: String? = null) =
        copy(railButtons = panels.filterValues { !it.hidden }.keys, profile = id)
}

internal const val DOCK_WORKSPACE_SCHEMA_VERSION = 1

/**
 * Вміст, який шапка панелі кладе по центру. [leading] означає «місце цим кнопкам виділяємо першим»:
 * у тісній шапці стискається назва панелі, а центральний блок лишається цілим. Не-leading центр
 * навпаки міряється останнім і сам стискається під те, що лишилось.
 */
@Stable
internal class DockPanelHeaderSlot(
    val leading: Boolean = false,
    val content: @Composable RowScope.() -> Unit,
)

/** Типізований опис панелі, який workspace передає reusable host. */
@Stable
internal class DockPanelSpec(
    val id: DockPanelId,
    val title: String,
    val side: DockSide = DockSide.LEFT,
    val icon: ImageVector? = null,
    val menu: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
    val toolbar: (@Composable RowScope.() -> Unit)? = null,
    /** Центр шапки: керування, яке належить саме цій панелі. Екрани, яким воно не потрібне, його не задають. */
    val headerCenter: DockPanelHeaderSlot? = null,
    val weight: Float = 1f,
    val opened: Boolean = true,
    /** Типовий режим до першої зміни розкладки: висувна панель замість місця на зоні. */
    val sheet: Boolean = false,
    /** Висувна панель не накриває праву стрічку: клік по її іконці лишається доступним і закриває панель. */
    val sheetKeepsRail: Boolean = false,
    val policy: DockPanelPolicy = DockPanelPolicy(),
    val contentPadding: Dp = 8.dp,
    /**
     * Шапка не займає рядок над вмістом, а лягає на нього напівпрозорою смугою, коли над блоком є
     * вказівник або дотик — для плеєра, де кожен рядок висоти забирає кадр. Назва, меню й перетягування
     * лишаються ті самі. Вмикати лише там, де Compose малює поверх вмісту (див. `playerSupportsComposeOverlay`).
     */
    val headerOverlay: Boolean = false,
    val content: @Composable () -> Unit,
)

internal data class DockedPanel(val spec: DockPanelSpec, val placement: DockPlacement) {
    val id get() = spec.id.value
}

private fun DockPlacement.normalizedFor(spec: DockPanelSpec): DockPlacement {
    val allowedSide = side.takeIf { it in spec.policy.allowedSides }
        ?: spec.side.takeIf { it in spec.policy.allowedSides }
        ?: spec.policy.allowedSides.first()
    val inSheet = sheet && spec.policy.canSheet
    return copy(
        side = allowedSide,
        // Блок у висувній панелі на зоні не стоїть — для зон, стрічок і піна він схований.
        hidden = inSheet || hidden && spec.policy.closable,
        floating = !inSheet && floating && spec.policy.movable && spec.policy.floatable,
        sheet = inSheet,
    )
}

internal fun List<DockPanelSpec>.resolveDock(layout: DockWorkspaceLayout) =
    mapIndexed { index, spec ->
        DockedPanel(
            spec,
            (layout.panels[spec.id.value]
                ?: DockPlacement(spec.side, index, weight = spec.weight, hidden = !spec.opened, sheet = spec.sheet))
                .normalizedFor(spec),
        )
    }

internal fun List<DockedPanel>.assignedTo(side: DockSide) =
    filter { !it.placement.floating && it.placement.side == side }.sortedBy { it.placement.order }

internal fun List<DockedPanel>.stackOn(side: DockSide) = assignedTo(side).filterNot { it.placement.hidden }

/**
 * Блоки, яких стосується пін: те, що справді стоїть на екрані. Плаваюче вікно й схована панель самі
 * собою нічого не фіксують, тож «усе закріплено» не має чекати на них.
 */
internal fun List<DockedPanel>.pinnable() = filter { !it.placement.floating && !it.placement.hidden }

/** Чи закріплено весь каркас — стан кнопки «Пін» і єдина умова, за якої зникають стрічки табів. */
internal fun List<DockedPanel>.allPinned() =
    pinnable().let { shown -> shown.isNotEmpty() && shown.all { it.placement.pinned } }

internal fun DockWorkspaceLayout.panelPinned(
    panels: List<DockedPanel>,
    id: String,
    pinned: Boolean,
): DockWorkspaceLayout {
    val current = panels.firstOrNull { it.id == id } ?: return this
    return with(id, (this.panels[id] ?: current.placement).copy(pinned = pinned))
}

/**
 * Пін одним рухом. Пишемо і в схованi панелі теж: інакше «відкріпити все» лишало б закріплений блок
 * чекати у стрічці й розкладка поверталася б замкненою.
 */
internal fun DockWorkspaceLayout.pinnedAll(panels: List<DockedPanel>, pinned: Boolean) =
    panels.filterNot { it.placement.floating }
        .fold(this) { layout, panel -> layout.panelPinned(panels, panel.id, pinned) }

/** Те саме для розкладки без специфікацій панелей — напр. профіль, який відкривають посиланням. */
internal fun DockWorkspaceLayout.pinnedAll(pinned: Boolean) =
    copy(panels = panels.mapValues { (_, placement) -> placement.copy(pinned = pinned) })

internal fun List<DockedPanel>.hasRoomOn(side: DockSide, id: String) =
    stackOn(side).count { it.id != id } < dockSideCapacity

internal fun DockWorkspaceLayout.docked(
    panels: List<DockedPanel>,
    id: String,
    side: DockSide,
    index: Int? = null,
): DockWorkspaceLayout {
    val current = panels.firstOrNull { it.id == id } ?: return this
    val changingSide = current.placement.side != side || current.placement.floating
    if ((changingSide && !current.spec.policy.movable) || side !in current.spec.policy.allowedSides) return this
    if (!panels.hasRoomOn(side, id)) return this

    val others = panels.stackOn(side).filter { it.id != id }
    val position = (index ?: others.size).coerceIn(0, others.size)
    val ordered = others.map { it.id }.toMutableList().also { it.add(position, id) }
    var result = expanded(side).with(
        id,
        current.placement.copy(side = side, floating = false, hidden = false, sheet = false),
    )
    ordered.forEachIndexed { order, panelId ->
        val placement = result.panels[panelId] ?: panels.first { it.id == panelId }.placement
        result = result.with(panelId, placement.copy(order = order))
    }
    return result
}

internal fun DockWorkspaceLayout.opened(panels: List<DockedPanel>, id: String): DockWorkspaceLayout {
    val current = panels.firstOrNull { it.id == id } ?: return this
    if (!current.placement.hidden && !current.placement.floating) return this
    val allowed = current.spec.policy.allowedSides
    val target = current.placement.side.takeIf { it in allowed && panels.hasRoomOn(it, id) }
        ?: DockSide.entries.firstOrNull { it in allowed && panels.hasRoomOn(it, id) }
        ?: return this
    return docked(panels, id, target)
}

internal fun DockWorkspaceLayout.visibilityToggled(
    panels: List<DockedPanel>,
    id: String,
): DockWorkspaceLayout {
    val current = panels.firstOrNull { it.id == id } ?: return this
    if (!current.spec.policy.closable && !current.placement.hidden) return this
    // «Сховати у стрічку» — буквально: кнопка лишається, інакше в закріпленому каркасі блок губився б.
    if (!current.placement.hidden) return with(id, current.placement.copy(hidden = true)).railButtonPinned(id)
    if (!panels.hasRoomOn(current.placement.side, id)) return this
    return expanded(current.placement.side).with(id, current.placement.copy(hidden = false, sheet = false))
}

/**
 * Перемкнути блок між висувною панеллю і зоною. У панель — кнопка лишається у стрічці (інакше
 * блок зникав би з очей разом із місцем на зоні); назад — блок стає у свій край, як «Показати».
 */
internal fun DockWorkspaceLayout.sheetToggled(panels: List<DockedPanel>, id: String): DockWorkspaceLayout {
    val current = panels.firstOrNull { it.id == id } ?: return this
    if (current.placement.sheet) return with(id, current.placement.copy(sheet = false, hidden = true)).opened(
        panels.map { if (it.id == id) it.copy(placement = it.placement.copy(sheet = false, hidden = true)) else it }, id,
    )
    if (!current.spec.policy.canSheet) return this
    return with(id, current.placement.copy(sheet = true, floating = false, pinned = false)).railButtonPinned(id)
}

internal fun DockWorkspaceLayout.floated(
    panels: List<DockedPanel>,
    id: String,
    x: Float,
    y: Float,
): DockWorkspaceLayout {
    val current = panels.firstOrNull { it.id == id } ?: return this
    if (!current.spec.policy.movable || !current.spec.policy.floatable) return this
    return with(id, current.placement.copy(floating = true, hidden = false, sheet = false, x = x, y = y))
}

internal fun DockWorkspaceLayout.stackResized(
    panels: List<DockedPanel>,
    side: DockSide,
    index: Int,
    delta: Float,
): DockWorkspaceLayout {
    val stack = panels.stackOn(side)
    if (index !in 0 until stack.lastIndex) return this
    val first = stack[index]
    val second = stack[index + 1]
    val firstPlacement = this.panels[first.id] ?: first.placement
    val secondPlacement = this.panels[second.id] ?: second.placement
    val total = firstPlacement.weight + secondPlacement.weight
    val limit = total * dockMinStackShare
    val firstWeight = (firstPlacement.weight + delta).coerceIn(limit, total - limit)
    return with(first.id, firstPlacement.copy(weight = firstWeight))
        .with(second.id, secondPlacement.copy(weight = total - firstWeight))
}

internal data class DockDropArea(val side: DockSide, val bounds: Rect)

/** Five non-overlapping rectangles. Corner ownership decides which edge reaches each outer corner. */
internal fun dockZoneRects(
    container: Rect,
    sideExtents: Map<DockSide, Float>,
    corners: DockCornerOwnership,
): Map<DockSide, Rect> {
    fun extent(side: DockSide) = (sideExtents[side] ?: 0f).coerceAtLeast(0f)
    fun fitted(first: Float, second: Float, available: Float): Pair<Float, Float> {
        val total = first + second
        if (total <= available || total <= 0f) return first to second
        val scale = available / total
        return first * scale to second * scale
    }
    val (leftWidth, rightWidth) = fitted(extent(DockSide.LEFT), extent(DockSide.RIGHT), container.width)
    val (topHeight, bottomHeight) = fitted(extent(DockSide.TOP), extent(DockSide.BOTTOM), container.height)
    val centerLeft = container.left + leftWidth
    val centerRight = container.right - rightWidth
    val centerTop = container.top + topHeight
    val centerBottom = container.bottom - bottomHeight
    return mapOf(
        DockSide.TOP to Rect(
            if (corners.topLeft == CornerOwner.VERTICAL) centerLeft else container.left,
            container.top,
            if (corners.topRight == CornerOwner.VERTICAL) centerRight else container.right,
            centerTop,
        ),
        DockSide.BOTTOM to Rect(
            if (corners.bottomLeft == CornerOwner.VERTICAL) centerLeft else container.left,
            centerBottom,
            if (corners.bottomRight == CornerOwner.VERTICAL) centerRight else container.right,
            container.bottom,
        ),
        DockSide.LEFT to Rect(
            container.left,
            if (corners.topLeft == CornerOwner.HORIZONTAL) centerTop else container.top,
            centerLeft,
            if (corners.bottomLeft == CornerOwner.HORIZONTAL) centerBottom else container.bottom,
        ),
        DockSide.RIGHT to Rect(
            centerRight,
            if (corners.topRight == CornerOwner.HORIZONTAL) centerTop else container.top,
            container.right,
            if (corners.bottomRight == CornerOwner.HORIZONTAL) centerBottom else container.bottom,
        ),
        DockSide.CENTER to Rect(centerLeft, centerTop, centerRight, centerBottom),
    )
}

/** Actual dock rectangles; an empty side previews the space it would occupy after the drop. */
internal fun dockDropAreas(
    container: Rect,
    actual: Map<DockSide, Rect>,
    sideSizes: Map<DockSide, Float>,
    minimumLength: Float,
    cornerOwnership: DockCornerOwnership = DockCornerOwnership(),
): List<DockDropArea> {
    if (container.width <= 0f || container.height <= 0f || minimumLength < 0f) return emptyList()
    fun size(side: DockSide) = (sideSizes[side] ?: dockMinSize).coerceAtLeast(0f)
    fun clamp(rect: Rect) = Rect(
        rect.left.coerceIn(container.left, container.right),
        rect.top.coerceIn(container.top, container.bottom),
        rect.right.coerceIn(container.left, container.right),
        rect.bottom.coerceIn(container.top, container.bottom),
    )
    fun minimum(rect: Rect, side: DockSide): Rect {
        val clamped = clamp(rect)
        if (side.isVerticalStrip && clamped.height < minimumLength) {
            val top = (clamped.center.y - minimumLength / 2f)
                .coerceIn(container.top, (container.bottom - minimumLength).coerceAtLeast(container.top))
            return clamped.copy(top = top, bottom = (top + minimumLength).coerceAtMost(container.bottom))
        }
        if ((side == DockSide.TOP || side == DockSide.BOTTOM) && clamped.width < minimumLength) {
            val left = (clamped.center.x - minimumLength / 2f)
                .coerceIn(container.left, (container.right - minimumLength).coerceAtLeast(container.left))
            return clamped.copy(left = left, right = (left + minimumLength).coerceAtMost(container.right))
        }
        return clamped
    }

    val prospective = dockZoneRects(
        container,
        DockSide.entries.associateWith { side ->
            when (side) {
                DockSide.LEFT, DockSide.RIGHT -> actual[side]?.width ?: size(side)
                DockSide.TOP, DockSide.BOTTOM -> actual[side]?.height ?: size(side)
                DockSide.CENTER -> 0f
            }
        },
        cornerOwnership,
    )
    fun area(side: DockSide) = actual[side] ?: prospective.getValue(side)
    return listOf(
        DockDropArea(DockSide.TOP, minimum(area(DockSide.TOP), DockSide.TOP)),
        DockDropArea(DockSide.BOTTOM, minimum(area(DockSide.BOTTOM), DockSide.BOTTOM)),
        DockDropArea(DockSide.LEFT, minimum(area(DockSide.LEFT), DockSide.LEFT)),
        DockDropArea(DockSide.RIGHT, minimum(area(DockSide.RIGHT), DockSide.RIGHT)),
        DockDropArea(DockSide.CENTER, clamp(area(DockSide.CENTER))),
    )
}

internal fun dockDropTarget(pointer: Offset, areas: List<DockDropArea>): DockSide? = areas
    .firstOrNull { it.bounds.contains(pointer) }
    ?.side
