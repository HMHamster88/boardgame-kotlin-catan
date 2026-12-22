<template>
    <div v-if="visible" class="cg-overlay" @click.self="close(false)">
        <section class="cg-modal" role="dialog" aria-modal="true" :aria-label="t('developmentCard')">
            <button type="button" class="cg-modal-close" :aria-label="t('cancel')" @click="close(false)">×</button>
            <div class="cg-modal-kicker">{{ t('developmentCard') }}</div>
            <div class="dev-top">
                <div class="dev-card-frame">
                    <img :src="developmentCardsImgs[developmentCard]" :alt="devName(developmentCard)">
                </div>
                <div class="dev-info">
                    <h2>{{ devName(developmentCard) }}</h2>
                    <p>{{ devDescription(developmentCard) }}</p>
                    <div :class="canApplyCard ? 'dev-effect' : 'dev-note'">
                        {{ canApplyCard ? devEffect(developmentCard) : viewNote }}
                    </div>
                </div>
            </div>

            <div v-if="canApplyCard && developmentCard === CatanDevelopmentCardType.MONOPOLY" class="dev-choices">
                <div class="dev-choice-group">
                    <div class="dev-choice-label">{{ t('chooseResourceType') }}</div>
                    <CatanResourceTypeSelector v-model="selectedResourceType" :disabled="!canChoose" />
                </div>
            </div>

            <div v-else-if="canApplyCard && developmentCard === CatanDevelopmentCardType.YEAR_OF_PLENTY" class="dev-choices">
                <div class="dev-choice-group">
                    <div class="dev-choice-label">{{ t('firstResource') }}</div>
                    <CatanResourceTypeSelector v-model="selectedResourceType" :disabled="!canChoose" />
                </div>
                <div class="dev-choice-group">
                    <div class="dev-choice-label">{{ t('secondResource') }}</div>
                    <CatanResourceTypeSelector v-model="selectedSecondResourceType" :disabled="!canChoose" />
                </div>
            </div>

            <div class="cg-modal-actions">
                <template v-if="canApplyCard">
                    <button type="button" class="cg-btn cg-btn-secondary" @click="close(false)">{{ t('cancel') }}</button>
                    <button type="button" class="cg-btn cg-btn-primary" :disabled="!canUseCard" @click="close(true)">
                        {{ t('use') }}
                    </button>
                </template>
                <button v-else type="button" class="cg-btn cg-btn-primary" @click="close(false)">{{ t('gotIt') }}</button>
            </div>
        </section>
    </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue';
import { useI18n } from 'vue-i18n';
import {
    CatanDevelopmentCardType,
    CatanResourceType,
    developmentCardIsUsable,
    resourcesByTypes,
    type CatanUseDevelopmentCardAction,
    type CatanUseResourceDevelopmentCardAction,
    type CatanUseResourceTypeDevelopmentCardAction
} from '../domain';
import { developmentCardsImgs } from './graphics';
import CatanResourceTypeSelector from './CatanResourceTypeSelector.vue';

const { t } = useI18n({
    locale: 'en',
    messages: {
        en: {
            developmentCard: 'Development card',
            cancel: 'Cancel',
            use: 'Use',
            gotIt: 'Got it',
            viewOnlyHint: 'You can use this card only during your turn. This is a preview.',
            chooseResourceType: 'Choose resource type',
            firstResource: 'First resource',
            secondResource: 'Second resource',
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
            descriptions: {
                KNIGNT: 'Move the robber to another hex and take one resource from a player with a building next to the new hex.',
                BUILD_ROADS: 'Build two roads for free without spending resources.',
                MONOPOLY: 'Name a resource — all other players give you every card of that type.',
                YEAR_OF_PLENTY: 'Take any two resources from the bank — they can be the same or different.',
                victory: 'Victory card: worth 1 victory point.'
            },
            effects: {
                KNIGNT: 'After playing, choose the new hex for the robber and the player to take a resource from.',
                BUILD_ROADS: 'After playing, choose two places for roads on the board.',
                MONOPOLY: 'Choose a resource type below, then press “Use”.',
                YEAR_OF_PLENTY: 'Choose two resources below, then press “Use”.',
                victory: 'You do not play this card — the point is already counted in your score.'
            }
        },
        ru: {
            developmentCard: 'Карта развития',
            cancel: 'Отмена',
            use: 'Использовать',
            gotIt: 'Понятно',
            viewOnlyHint: 'Применить карту можно только в свой ход. Это просмотр.',
            chooseResourceType: 'Какой ресурс забрать',
            firstResource: 'Первый ресурс',
            secondResource: 'Второй ресурс',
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
            descriptions: {
                KNIGNT: 'Сдвиньте разбойника на другое поле и заберите один ресурс у игрока, у которого есть постройка рядом с новым полем.',
                BUILD_ROADS: 'Бесплатно постройте две дороги, не тратя ресурсы за них.',
                MONOPOLY: 'Назовите ресурс — все остальные игроки отдадут вам все свои карты этого типа.',
                YEAR_OF_PLENTY: 'Возьмите из банка два любых ресурса — можно одинаковые или разные.',
                victory: 'Победная карта: приносит 1 победное очко.'
            },
            effects: {
                KNIGNT: 'После применения выберите новое поле для разбойника и игрока, у которого забрать ресурс.',
                BUILD_ROADS: 'После применения выберите два места для дорог на поле.',
                MONOPOLY: 'Выберите тип ресурса ниже, затем нажмите «Использовать».',
                YEAR_OF_PLENTY: 'Выберите два ресурса ниже, затем нажмите «Использовать».',
                victory: 'Разыгрывать карту не нужно — очко уже учитывается в вашей сумме.'
            }
        }
    }
});

const props = defineProps({
    isLocalPlayerTurn: {
        type: Boolean,
        required: true
    }
});

const visible = ref(false);
const developmentCard = ref<CatanDevelopmentCardType>(CatanDevelopmentCardType.KNIGNT);
const applyAllowed = ref(false);
const selectedResourceType = ref<CatanResourceType | undefined>();
const selectedSecondResourceType = ref<CatanResourceType | undefined>();

let resolveOpen: ((action: CatanUseDevelopmentCardAction | undefined) => void) | undefined;

const isUsable = computed(() => developmentCardIsUsable[developmentCard.value] === true);
const canApplyCard = computed(() => applyAllowed.value && isUsable.value);
const canChoose = computed(() => canApplyCard.value);
const viewNote = computed(() => (isUsable.value ? t('viewOnlyHint') : t('effects.victory')));

const canUseCard = computed(() => {
    if (!canApplyCard.value) {
        return false;
    }
    switch (developmentCard.value) {
        case CatanDevelopmentCardType.MONOPOLY:
            return selectedResourceType.value !== undefined;
        case CatanDevelopmentCardType.YEAR_OF_PLENTY:
            return selectedResourceType.value !== undefined && selectedSecondResourceType.value !== undefined;
        default:
            return true;
    }
});

const devName = (card: CatanDevelopmentCardType) => t(`devCards.${card}`);

function isVictoryCard(card: CatanDevelopmentCardType) {
    return !developmentCardIsUsable[card];
}

function devDescription(card: CatanDevelopmentCardType) {
    if (isVictoryCard(card)) {
        return t('descriptions.victory');
    }
    return t(`descriptions.${card}`);
}

function devEffect(card: CatanDevelopmentCardType) {
    if (isVictoryCard(card)) {
        return t('effects.victory');
    }
    return t(`effects.${card}`);
}

function open(
    card: CatanDevelopmentCardType,
    canApply = props.isLocalPlayerTurn && developmentCardIsUsable[card] === true
): Promise<CatanUseDevelopmentCardAction | undefined> {
    if (resolveOpen) {
        resolveOpen(undefined);
        resolveOpen = undefined;
    }
    developmentCard.value = card;
    applyAllowed.value = canApply;
    selectedResourceType.value = undefined;
    selectedSecondResourceType.value = undefined;
    visible.value = true;
    return new Promise(resolve => {
        resolveOpen = resolve;
    });
}

function createAction(): CatanUseDevelopmentCardAction | undefined {
    if (!applyAllowed.value || !developmentCardIsUsable[developmentCard.value]) {
        return undefined;
    }
    switch (developmentCard.value) {
        case CatanDevelopmentCardType.MONOPOLY: {
            if (!selectedResourceType.value) {
                return undefined;
            }
            const action: CatanUseResourceTypeDevelopmentCardAction = {
                type: 'CatanUseDevelopmentCardAction',
                developmentCard: developmentCard.value,
                resourcesType: selectedResourceType.value
            };
            return action;
        }
        case CatanDevelopmentCardType.YEAR_OF_PLENTY: {
            if (!selectedResourceType.value || !selectedSecondResourceType.value) {
                return undefined;
            }
            const action: CatanUseResourceDevelopmentCardAction = {
                type: 'CatanUseDevelopmentCardAction',
                developmentCard: developmentCard.value,
                resources: resourcesByTypes(selectedResourceType.value, selectedSecondResourceType.value)
            };
            return action;
        }
    }
    return {
        type: 'CatanUseDevelopmentCardAction',
        developmentCard: developmentCard.value
    };
}

function close(save: boolean) {
    if (save && !canUseCard.value) {
        return;
    }
    const action = save ? createAction() : undefined;
    visible.value = false;
    const resolve = resolveOpen;
    resolveOpen = undefined;
    resolve?.(action);
}

function onKeydown(event: KeyboardEvent) {
    if (visible.value && event.key === 'Escape') {
        close(false);
    }
}

onMounted(() => window.addEventListener('keydown', onKeydown));
onUnmounted(() => {
    window.removeEventListener('keydown', onKeydown);
    resolveOpen?.(undefined);
    resolveOpen = undefined;
});

defineExpose({ open });
</script>
