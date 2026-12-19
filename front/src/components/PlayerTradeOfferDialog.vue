<template>
    <div v-if="visible" class="cg-overlay">
        <section class="cg-modal" role="dialog" aria-modal="true" :aria-label="t('incomingOffer')">
            <div class="cg-modal-kicker">{{ t('incomingOffer') }}</div>
            <h2>{{ t('playerTradeOffer', { player: playerName }) }}</h2>
            <p>{{ t('incomingHint') }}</p>

            <div class="cg-offer">
                <div class="offer-side">
                    <small>{{ t('playerGives', { player: playerName }) }}</small>
                    <div class="offer-tokens">
                        <span v-for="[resource, count] in nonNullOffered" :key="resource" class="offer-token">
                            <img :src="resourcesImages[resource]" :alt="resourceName(resource)">
                            <span>{{ resourceName(resource) }} ×{{ count }}</span>
                        </span>
                    </div>
                </div>
                <span class="trade-arrow" aria-hidden="true">⇄</span>
                <div class="offer-side want">
                    <small>{{ t('playerWants', { player: playerName }) }}</small>
                    <div class="offer-tokens">
                        <span v-for="[resource, count] in nonNullRequired" :key="resource" class="offer-token"
                            :class="{ missing: !hasResources(resource) }">
                            <img :src="resourcesImages[resource]" :alt="resourceName(resource)">
                            <span>{{ resourceName(resource) }} ×{{ count }}</span>
                        </span>
                    </div>
                    <span class="offer-have" :class="{ low: !hasEnough }">{{ haveText }}</span>
                </div>
            </div>

            <ResorcesComponent :resources="availableResources" :label="t('yourResources')"
                :sublabel="t('yourCardsOnly')" />

            <div class="cg-modal-actions">
                <button type="button" class="cg-btn cg-btn-secondary" :disabled="submitted" @click="answer(false)">
                    {{ t('reject') }}
                </button>
                <button type="button" class="cg-btn cg-btn-primary" :disabled="submitted || !canAccept"
                    @click="answer(true)">
                    {{ t('accept') }}
                </button>
            </div>
        </section>
    </div>
</template>

<script setup lang="ts">
import { computed, ref, watch, type PropType } from 'vue';
import { useI18n } from 'vue-i18n';
import type { Player } from 'boardgame-web-common';
import { recordEntries } from 'boardgame-web-common';
import {
    CatanResourceType,
    TradeAnswerState,
    type CatanPlayerTradeOffer,
    type CatanResources
} from '../domain';
import { resourcesImages } from './graphics';
import ResorcesComponent from './ResorcesComponent.vue';

const { t } = useI18n({
    locale: 'en',
    messages: {
        en: {
            incomingOffer: 'Incoming trade offer',
            playerTradeOffer: '{player} offers a trade',
            incomingHint: 'The exchange happens at the same moment after both sides confirm. Check the deal before accepting.',
            playerGives: '{player} gives',
            playerWants: '{player} asks',
            yourResources: 'Your resources',
            yourCardsOnly: 'only your cards',
            haveEnough: 'You have: {details}',
            haveMissing: 'Not enough: {details}',
            reject: 'Reject',
            accept: 'Accept exchange',
            resources: {
                WOOD: 'Wood',
                WOOL: 'Sheep',
                GRAIN: 'Wheat',
                CLAY: 'Brick',
                ORE: 'Ore'
            }
        },
        ru: {
            incomingOffer: 'Входящий обмен',
            playerTradeOffer: '{player} предлагает обмен',
            incomingHint: 'Обмен произойдёт одновременно после подтверждения. Проверьте состав сделки перед принятием.',
            playerGives: '{player} отдаёт',
            playerWants: '{player} просит',
            yourResources: 'Ваши ресурсы',
            yourCardsOnly: 'только ваши карты',
            haveEnough: '✓ У вас есть: {details}',
            haveMissing: 'Не хватает: {details}',
            reject: 'Отклонить',
            accept: 'Принять обмен',
            resources: {
                WOOD: 'Дерево',
                WOOL: 'Овца',
                GRAIN: 'Пшеница',
                CLAY: 'Кирпич',
                ORE: 'Руда'
            }
        }
    }
});

const props = defineProps({
    availableResources: {
        type: Object as PropType<CatanResources>,
        required: true
    },
    playerTradeOffer: {
        type: Object as PropType<CatanPlayerTradeOffer | undefined>,
        required: true
    },
    localPlayerId: {
        type: String,
        required: true
    },
    players: {
        type: Object as PropType<Player[]>,
        required: true
    }
});

const emit = defineEmits({
    result(_result: boolean) {
        return true;
    }
});

const submitted = ref(false);

const resourceName = (type: CatanResourceType) => t(`resources.${type}`);

const localAnswer = computed(() => props.playerTradeOffer?.answers.find(answer => answer.playerId === props.localPlayerId));

const showDialog = computed(() => {
    if (!props.playerTradeOffer) {
        return false;
    }
    if (props.playerTradeOffer.playerId === props.localPlayerId) {
        return false;
    }
    const answer = localAnswer.value;
    return !!answer && answer.state === TradeAnswerState.WAITING_FOR_ANSWER;
});

const visible = computed(() => showDialog.value && !submitted.value);

const playerName = computed(() => {
    return props.players.find(player => player.userId === props.playerTradeOffer?.playerId)?.name ?? '';
});

const nonNullOffered = computed(() => {
    if (!props.playerTradeOffer) {
        return [];
    }
    return recordEntries(props.playerTradeOffer.offered)
        .filter(([, count]) => count > 0) as [CatanResourceType, number][];
});

const nonNullRequired = computed(() => {
    if (!props.playerTradeOffer) {
        return [];
    }
    return recordEntries(props.playerTradeOffer.required)
        .filter(([, count]) => count > 0) as [CatanResourceType, number][];
});

function hasResources(resourceType: CatanResourceType) {
    if (!props.playerTradeOffer) {
        return false;
    }
    const available = props.availableResources[resourceType] ?? 0;
    const required = props.playerTradeOffer.required[resourceType] ?? 0;
    return available >= required;
}

const canAccept = computed(() => nonNullRequired.value.every(([resource, count]) => {
    return (props.availableResources[resource] ?? 0) >= count;
}));

const hasEnough = computed(() => canAccept.value);

const haveText = computed(() => {
    const details = nonNullRequired.value
        .map(([resource, count]) => `${resourceName(resource)} ${props.availableResources[resource] ?? 0}/${count}`)
        .join(', ');
    return hasEnough.value
        ? t('haveEnough', { details })
        : t('haveMissing', { details });
});

watch(() => [props.playerTradeOffer?.playerId, localAnswer.value?.state], () => {
    submitted.value = false;
});

function answer(accepted: boolean) {
    if (submitted.value) {
        return;
    }
    if (accepted && !canAccept.value) {
        return;
    }
    submitted.value = true;
    emit('result', accepted);
}
</script>
