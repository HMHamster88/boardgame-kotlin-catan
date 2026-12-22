<template>
    <div class="catan-board-view">
        <CatanLowPolyBoard v-if="mode === '3d'" ref="lowPolyBoard" :field="field" :players="players"
            :longest-road="longestRoad" :all-dice-value="allDiceValue" :highlight-vertices="highlightVertices"
            :highlight-edges="highlightEdges" :interactive="interactive" @hex-click="forwardHexClick"
            @road-overlay-click="forwardRoadClick" @intersection-overlay-click="forwardIntersectionClick"
            @unavailable="onUnavailable">
        </CatanLowPolyBoard>
        <CatanHexGrid v-else :field="field" :players="players" :longest-road="longestRoad"
            :all-dice-value="allDiceValue" :highlight-vertices="highlightVertices" :highlight-edges="highlightEdges"
            @hex-click="forwardHexClick" @road-overlay-click="forwardRoadClick"
            @intersection-overlay-click="forwardIntersectionClick">
        </CatanHexGrid>

        <div ref="viewSwitchRef" class="catan-view-switch" role="group" :aria-label="t('viewSwitch')">
            <button type="button" :class="{ active: mode === '2d' }" :title="t('switchTo2d')"
                :aria-pressed="mode === '2d'" @click="setMode('2d')">2D</button>
            <button type="button" :class="{ active: mode === '3d' }" :title="t('switchTo3d')"
                :aria-pressed="mode === '3d'" :disabled="webglFailed" @click="setMode('3d')">3D</button>
            <button v-if="mode === '3d'" type="button" class="camera-reset" :title="t('resetCamera')"
                :aria-label="t('resetCamera')" @click="resetCamera">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round"
                    stroke-linejoin="round" aria-hidden="true">
                    <path d="M4 12a8 8 0 1 0 2.6-5.9" />
                    <path d="M4 4v4h4" />
                </svg>
            </button>
            <button v-if="mode === '3d'" type="button" class="camera-help" :class="{ 'is-open': helpOpen }"
                :title="t('controlsHelp')" :aria-label="t('controlsHelp')" aria-haspopup="dialog"
                :aria-expanded="helpOpen" @click="toggleHelp">
                <span aria-hidden="true">?</span>
            </button>
            <Transition name="catan-help-pop">
                <div v-if="mode === '3d' && helpOpen" class="catan-controls-help" role="dialog"
                    :aria-label="t('controlsHelp')">
                    <div class="help-title">{{ touchHints ? t('controlsHelpTouchTitle') : t('controlsHelpMouseTitle') }}</div>
                    <ul class="help-hints">
                        <li v-for="hint in controlHints" :key="hint.badge + hint.text">
                            <span class="help-badge">{{ hint.badge }}</span>
                            <span class="help-text">{{ hint.text }}</span>
                        </li>
                    </ul>
                    <div class="help-foot">{{ t('controlsHelpReset') }}</div>
                </div>
            </Transition>
        </div>
    </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, useTemplateRef, type PropType } from 'vue';
import { useI18n } from 'vue-i18n';
import type { Player, Vector2D, Vector2DLike } from 'boardgame-web-common';
import type { CatanField, CatanRoad, CatanTerrainHex } from '../domain';
import CatanHexGrid from './CatanHexGrid.vue';
import CatanLowPolyBoard from './CatanLowPolyBoard.vue';

const VIEW_STORAGE_KEY = 'catan.boardViewMode';
type BoardViewMode = '2d' | '3d';
interface ControlHint {
    badge: string
    text: string
}

const { t } = useI18n({
    locale: 'en',
    messages: {
        en: {
            viewSwitch: 'Board view',
            switchTo2d: 'Classic 2D board',
            switchTo3d: 'Low Poly 3D board',
            resetCamera: 'Reset camera',
            controlsHelp: '3D view controls',
            controlsHelpMouseTitle: 'Mouse controls',
            controlsHelpTouchTitle: 'Touch gestures',
            helpBadgeLmb: 'LMB',
            helpMouseRotate: 'Drag to rotate the camera',
            helpBadgeRmb: 'RMB',
            helpMousePan: 'Drag to pan across the board',
            helpBadgeWheel: 'Wheel',
            helpMouseZoom: 'Scroll to zoom in or out',
            helpBadgeOneFinger: '1 finger',
            helpTouchPan: 'Drag to pan across the board',
            helpBadgeTwist: 'Twist',
            helpTouchTwist: 'Rotate two fingers to turn the view around',
            helpBadgeTilt: '↑ ↓',
            helpTouchTilt: 'Move two fingers up or down to tilt the camera',
            helpBadgePinch: 'Pinch',
            helpTouchZoom: 'Pinch or spread two fingers to zoom',
            helpBadgeSide: '← →',
            helpTouchSidePan: 'Move two fingers sideways to pan horizontally',
            controlsHelpReset: 'The reset button returns the camera to its starting view.'
        },
        ru: {
            viewSwitch: 'Вид поля',
            switchTo2d: 'Обычный 2D-вид',
            switchTo3d: 'Объёмный Low Poly 3D-вид',
            resetCamera: 'Сбросить камеру',
            controlsHelp: 'Управление 3D-видом',
            controlsHelpMouseTitle: 'Управление мышью',
            controlsHelpTouchTitle: 'Управление жестами',
            helpBadgeLmb: 'ЛКМ',
            helpMouseRotate: 'Перетаскивайте — вращение камеры',
            helpBadgeRmb: 'ПКМ',
            helpMousePan: 'Перетаскивайте — перемещение по полю',
            helpBadgeWheel: 'Колесо',
            helpMouseZoom: 'Прокрутка — приближение и отдаление',
            helpBadgeOneFinger: '1 палец',
            helpTouchPan: 'Проведите — перемещение по полю',
            helpBadgeTwist: 'Скрутка',
            helpTouchTwist: 'Вращайте двумя пальцами — поворот камеры вокруг оси',
            helpBadgeTilt: '↑ ↓',
            helpTouchTilt: 'Двигайте двумя пальцами вверх или вниз — наклон камеры',
            helpBadgePinch: 'Щипок',
            helpTouchZoom: 'Сводите или разводите пальцы — масштаб',
            helpBadgeSide: '← →',
            helpTouchSidePan: 'Двигайте двумя пальцами влево или вправо — сдвиг по горизонтали',
            controlsHelpReset: 'Кнопка сброса возвращает камеру в исходный вид.',
        }
    }
});

const props = defineProps({
    field: {
        type: Object as PropType<CatanField>,
        required: true
    },
    players: {
        type: Array as PropType<Player[]>,
        default: () => []
    },
    longestRoad: {
        type: Array as PropType<CatanRoad[]>,
        default: () => []
    },
    allDiceValue: {
        type: Number,
        default: 0
    },
    highlightVertices: {
        type: Function as PropType<(position: Vector2DLike) => boolean>,
        required: false
    },
    highlightEdges: {
        type: Function as PropType<(position: Vector2DLike) => boolean>,
        required: false
    },
    interactive: {
        type: Boolean,
        default: true
    }
});

const emit = defineEmits<{
    (e: 'hexClick', hex: CatanTerrainHex): void
    (e: 'roadOverlayClick', position: Vector2D): void
    (e: 'intersectionOverlayClick', position: Vector2D): void
}>();

function readStoredMode(): BoardViewMode {
    try {
        return window.localStorage.getItem(VIEW_STORAGE_KEY) === '2d' ? '2d' : '3d';
    } catch {
        return '3d';
    }
}

function persistMode(value: BoardViewMode) {
    try {
        window.localStorage.setItem(VIEW_STORAGE_KEY, value);
    } catch {
        // Storage may be unavailable in private mode; keep the in-memory preference.
    }
}

const mode = ref<BoardViewMode>(readStoredMode());
const webglFailed = ref(false);
const lowPolyBoard = useTemplateRef('lowPolyBoard');
const viewSwitchRef = useTemplateRef<HTMLElement>('viewSwitchRef');
const helpOpen = ref(false);
const touchHints = ref(false);

function prefersTouchControls() {
    if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
        return false;
    }
    return window.matchMedia('(hover: none) and (pointer: coarse)').matches;
}

const controlHints = computed<ControlHint[]>(() => touchHints.value
    ? [
        { badge: t('helpBadgeOneFinger'), text: t('helpTouchPan') },
        { badge: t('helpBadgeTwist'), text: t('helpTouchTwist') },
        { badge: t('helpBadgeTilt'), text: t('helpTouchTilt') },
        { badge: t('helpBadgePinch'), text: t('helpTouchZoom') },
        { badge: t('helpBadgeSide'), text: t('helpTouchSidePan') }
    ]
    : [
        { badge: t('helpBadgeLmb'), text: t('helpMouseRotate') },
        { badge: t('helpBadgeRmb'), text: t('helpMousePan') },
        { badge: t('helpBadgeWheel'), text: t('helpMouseZoom') }
    ]);

function toggleHelp() {
    if (mode.value !== '3d') {
        return;
    }
    if (!helpOpen.value) {
        touchHints.value = prefersTouchControls();
    }
    helpOpen.value = !helpOpen.value;
}

function handleDocumentPointerDown(event: PointerEvent) {
    if (!helpOpen.value) {
        return;
    }
    const target = event.target;
    if (target instanceof Node && viewSwitchRef.value?.contains(target)) {
        return;
    }
    helpOpen.value = false;
}

function handleDocumentKeydown(event: KeyboardEvent) {
    if (event.key === 'Escape') {
        helpOpen.value = false;
    }
}

onMounted(() => {
    document.addEventListener('pointerdown', handleDocumentPointerDown);
    document.addEventListener('keydown', handleDocumentKeydown);
});

onUnmounted(() => {
    document.removeEventListener('pointerdown', handleDocumentPointerDown);
    document.removeEventListener('keydown', handleDocumentKeydown);
});

function setMode(value: BoardViewMode) {
    if (value === '3d' && webglFailed.value) {
        return;
    }
    helpOpen.value = false;
    mode.value = value;
    persistMode(value);
}

function onUnavailable() {
    webglFailed.value = true;
    helpOpen.value = false;
    mode.value = '2d';
}

function resetCamera() {
    helpOpen.value = false;
    lowPolyBoard.value?.resetCamera();
}

function forwardHexClick(hex: CatanTerrainHex) {
    emit('hexClick', hex);
}

function forwardRoadClick(position: Vector2D) {
    emit('roadOverlayClick', position);
}

function forwardIntersectionClick(position: Vector2D) {
    emit('intersectionOverlayClick', position);
}
</script>
