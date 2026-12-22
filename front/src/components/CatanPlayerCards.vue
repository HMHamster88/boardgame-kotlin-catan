<template>
    <div class="cg-card hand-card">
        <div class="cg-card-head">
            <div class="hand-heading">
                <h3>{{ handTitle }}</h3>
                <small>{{ handSubtitle }}</small>
            </div>
            <span class="hand-total" :title="t('totalResources')">
                <small>{{ t('total') }}</small> <b>{{ allResourcesCount }}</b>
            </span>
        </div>

        <div class="resource-cards">
            <button v-for="resource in resourceTypes" :key="resource" type="button" class="resource-card"
                :class="{ selectable: discardMode, picked: selectedCount(resource) > 0 }"
                :disabled="!discardMode || (resources[resource] ?? 0) === 0" :title="resourceName(resource)"
                @click="resourceClick(resource)">
                <span v-if="selectedCount(resource) > 0" class="picked-badge">{{ selectedCount(resource) }}</span>
                <img :src="resourcesImages[resource]" :alt="resourceName(resource)">
                <b>{{ resources[resource] ?? 0 }}</b>
                <small>{{ resourceName(resource) }}</small>
            </button>
        </div>

        <template v-if="devCardGroups.length > 0">
            <div class="hand-section-label">
                <span>{{ t('developmentCards') }}</span>
                <small>{{ isLocalPlayerTurn ? t('clickToUse') : t('clickToView') }}</small>
            </div>
            <div class="dev-row">
                <button v-for="group in devCardGroups" :key="group.type" type="button" class="dev-chip"
                    :class="{ usable: isUsable(group.type) && isLocalPlayerTurn }"
                    :title="devTitle(group.type)" @click="clickDevCard(group.type)">
                    <span class="dev-chip-icon"><DevCardIcon :type="group.type" /></span>
                    <span class="dev-chip-name">{{ devName(group.type) }}</span>
                    <b v-if="group.count > 1">×{{ group.count }}</b>
                    <span v-if="!isLocalPlayerTurn" class="apply-hint">{{ t('view') }}</span>
                    <span v-else-if="!isUsable(group.type)" class="apply-hint">{{ t('point') }}</span>
                    <span v-else class="apply-hint">{{ t('apply') }}</span>
                </button>
            </div>
        </template>

        <template v-if="openedGroups.length > 0">
            <div class="hand-section-label">
                <span>{{ t('openedDevelopmentCards') }}</span>
                <small>{{ t('publicInfo') }}</small>
            </div>
            <div class="opened-row">
                <span v-for="group in openedGroups" :key="group.type" class="opened-chip" :title="devName(group.type)">
                    <span class="dev-chip-icon"><DevCardIcon :type="group.type" /></span>
                    {{ devName(group.type) }}<template v-if="group.count > 1"> ×{{ group.count }}</template>
                </span>
            </div>
        </template>

        <template v-if="specialCardsSummary.length > 0">
            <div class="hand-section-label">
                <span>{{ t('specialCards') }}</span>
                <small>{{ t('publicInfo') }}</small>
            </div>
            <div class="special-row">
                <span v-for="item in specialCardsSummary" :key="item.card" class="special-chip">
                    <i :style="{ background: item.ownerColor }"></i>{{ specialName(item.card) }}: <b>{{ item.ownerName }}</b>
                </span>
            </div>
        </template>

        <DevelopmentCardDialog ref="devCardDialog" :is-local-player-turn="isLocalPlayerTurn" />
    </div>
</template>

<script setup lang="ts">
import { computed, useTemplateRef, watch, type PropType } from 'vue';
import { useI18n } from 'vue-i18n';
import {
    CatanDevelopmentCardType,
    CatanResourceType,
    CatanSpecialCard,
    developmentCardIsUsable,
    getAllResourcesCount,
    initResources,
    type CatanResources,
    type CatanUseDevelopmentCardAction
} from '../domain';
import { resourcesImages } from './graphics';
import DevCardIcon from './DevCardIcon.vue';
import DevelopmentCardDialog from './DevelopmentCardDialog.vue';

const { t } = useI18n({
    locale: 'en',
    messages: {
        en: {
            yourHand: 'Your hand',
            yourCardsOnly: 'Only your resources and cards',
            total: 'Total',
            totalResources: 'Total resources in hand',
            discardTitle: 'Choose cards to discard',
            selectedOf: 'Selected {selected} of {count}',
            developmentCards: 'Development cards',
            openedDevelopmentCards: 'Used development cards',
            specialCards: 'Special cards',
            publicInfo: 'visible to all',
            clickToUse: 'click to use',
            clickToView: 'click to view',
            notYourTurn: 'not your turn',
            apply: 'use',
            view: 'view',
            point: 'point',
            resources: {
                WOOD: 'Wood',
                WOOL: 'Sheep',
                GRAIN: 'Wheat',
                CLAY: 'Brick',
                ORE: 'Ore'
            },
            devCards: {
                KNIGNT: 'Knight',
                BUILD_ROADS: 'Road building',
                MONOPOLY: 'Monopoly',
                YEAR_OF_PLENTY: 'Year of plenty',
                CHAPEL: 'Chapel',
                GREAT_HALL: 'Town hall',
                LIBRARY: 'Library',
                MARKET: 'Market',
                UNIVERSITY: 'University'
            },
            specials: {
                LONGEST_ROAD: 'Longest road',
                BIGGEST_ARMY: 'Biggest army'
            }
        },
        ru: {
            yourHand: 'Ваша рука',
            yourCardsOnly: 'Только ваши ресурсы и карты',
            total: 'Всего',
            totalResources: 'Всего ресурсов на руке',
            discardTitle: 'Выберите карты для сброса',
            selectedOf: 'Выбрано {selected} из {count}',
            developmentCards: 'Карты развития',
            openedDevelopmentCards: 'Открытые карты развития',
            specialCards: 'Особые карты',
            publicInfo: 'видны всем',
            clickToUse: 'нажмите, чтобы применить',
            clickToView: 'нажмите, чтобы посмотреть',
            notYourTurn: 'не ваш ход',
            apply: 'применить',
            view: 'посмотреть',
            point: 'очко',
            resources: {
                WOOD: 'Дерево',
                WOOL: 'Овца',
                GRAIN: 'Пшеница',
                CLAY: 'Кирпич',
                ORE: 'Руда'
            },
            devCards: {
                KNIGNT: 'Рыцарь',
                BUILD_ROADS: 'Строительство дорог',
                MONOPOLY: 'Монополия',
                YEAR_OF_PLENTY: 'Год изобилия',
                CHAPEL: 'Часовня',
                GREAT_HALL: 'Ратуша',
                LIBRARY: 'Библиотека',
                MARKET: 'Рынок',
                UNIVERSITY: 'Университет'
            },
            specials: {
                LONGEST_ROAD: 'Самая длинная дорога',
                BIGGEST_ARMY: 'Самая большая армия'
            }
        }
    }
});

interface SpecialCardSummary {
    card: CatanSpecialCard
    ownerName: string
    ownerColor: string
}

const props = defineProps({
    resources: {
        type: Object as PropType<CatanResources>,
        required: true
    },
    developmentCards: {
        type: Object as PropType<CatanDevelopmentCardType[]>,
        required: true
    },
    openedDevelopmentCards: {
        type: Object as PropType<CatanDevelopmentCardType[]>,
        required: true
    },
    specialCardsSummary: {
        type: Array as PropType<SpecialCardSummary[]>,
        default: () => []
    },
    isLocalPlayerTurn: {
        type: Boolean,
        required: true
    },
    discardCount: {
        type: Number,
        default: 0
    }
});

const emit = defineEmits<{
    (e: 'useDevCard', action: CatanUseDevelopmentCardAction): void
}>();

const model = defineModel<CatanResources>({ default: () => initResources({}) });

const resourceTypes = Object.values(CatanResourceType);
const devCardDialog = useTemplateRef('devCardDialog');

const discardMode = computed(() => props.discardCount > 0);
const allResourcesCount = computed(() => getAllResourcesCount(props.resources));

const selectedResources = computed<CatanResources>(() => model.value ?? initResources({}));
const selectedCount = (resource: CatanResourceType) => selectedResources.value[resource] ?? 0;
const selectedTotal = computed(() => getAllResourcesCount(selectedResources.value));

const handTitle = computed(() => (discardMode.value ? t('discardTitle') : t('yourHand')));
const handSubtitle = computed(() => (discardMode.value
    ? t('selectedOf', { selected: selectedTotal.value, count: props.discardCount })
    : t('yourCardsOnly')));

const devCardGroups = computed(() => groupCards(props.developmentCards));
const openedGroups = computed(() => groupCards(props.openedDevelopmentCards));

const resourceName = (type: CatanResourceType) => t(`resources.${type}`);
const devName = (type: CatanDevelopmentCardType) => t(`devCards.${type}`);
const specialName = (card: CatanSpecialCard) => t(`specials.${card}`);
const isUsable = (type: CatanDevelopmentCardType) => developmentCardIsUsable[type] === true;
const devTitle = (type: CatanDevelopmentCardType) => (isUsable(type) && props.isLocalPlayerTurn
    ? `${t('apply')}: ${devName(type)}`
    : `${t('view')}: ${devName(type)}`);

watch(() => props.discardCount, (next, previous) => {
    if (next !== previous) {
        clearSelection();
    }
});

function groupCards(cards: CatanDevelopmentCardType[]) {
    const counts = new Map<CatanDevelopmentCardType, number>();
    cards.forEach(card => counts.set(card, (counts.get(card) ?? 0) + 1));
    return Object.values(CatanDevelopmentCardType)
        .filter(type => (counts.get(type) ?? 0) > 0)
        .map(type => ({ type, count: counts.get(type) ?? 0 }));
}

function clearSelection() {
    if (model.value && getAllResourcesCount(model.value) !== 0) {
        model.value = initResources({});
    }
}

function resourceClick(resource: CatanResourceType) {
    if (!discardMode.value) {
        return;
    }
    const owned = props.resources[resource] ?? 0;
    if (owned <= 0) {
        return;
    }
    const next = initResources({ ...selectedResources.value });
    const picked = next[resource];
    if (selectedTotal.value >= props.discardCount) {
        if (picked > 0) {
            next[resource] = picked - 1;
            model.value = next;
        }
        return;
    }
    if (picked >= owned) {
        next[resource] = 0;
    } else {
        next[resource] = picked + 1;
    }
    model.value = next;
}

async function clickDevCard(devCard: CatanDevelopmentCardType) {
    const canApply = isUsable(devCard) && props.isLocalPlayerTurn;
    const action = await devCardDialog.value?.open(devCard, canApply);
    if (action) {
        emit('useDevCard', action);
    }
}
</script>
