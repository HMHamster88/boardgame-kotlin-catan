<template>
    <div v-if="visible" class="cg-overlay">
        <section class="cg-modal" role="dialog" aria-modal="true" :aria-label="t('title')">
            <div class="cg-modal-kicker">{{ t('kicker') }}</div>
            <h2>{{ title }}</h2>
            <p>{{ subtitle }}</p>

            <div v-if="offer" class="cg-offer compact">
                <div class="offer-side">
                    <small>{{ t('youGive') }}</small>
                    <div class="offer-tokens">
                        <span v-for="[resource, count] in offeredTokens" :key="resource" class="offer-token">
                            <img :src="resourcesImages[resource]" :alt="resourceName(resource)">
                            <span>{{ resourceName(resource) }} ×{{ count }}</span>
                        </span>
                    </div>
                </div>
                <span class="trade-arrow" aria-hidden="true">⇄</span>
                <div class="offer-side want">
                    <small>{{ t('youGet') }}</small>
                    <div class="offer-tokens">
                        <span v-for="[resource, count] in requiredTokens" :key="resource" class="offer-token">
                            <img :src="resourcesImages[resource]" :alt="resourceName(resource)">
                            <span>{{ resourceName(resource) }} ×{{ count }}</span>
                        </span>
                    </div>
                </div>
            </div>

            <template v-if="isChoosing">
                <div class="pick-label">{{ t('acceptedPlayers') }}</div>
                <div class="player-pick-list">
                    <button v-for="answer in acceptedAnswers" :key="answer.playerId" type="button" class="player-pick"
                        :class="{ selected: selectedAcceptedId === answer.playerId }"
                        :aria-pressed="selectedAcceptedId === answer.playerId" @click="selectedAcceptedId = answer.playerId">
                        <span class="avatar-dot" :style="{ backgroundColor: answer.player?.color ?? '#7e877e' }">
                            {{ initial(answer.player?.name ?? '?') }}
                        </span>
                        <span class="player-pick-info">
                            <b>{{ answer.player?.name ?? answer.playerId }}</b>
                            <small>{{ t('acceptedDeal') }}</small>
                        </span>
                        <span class="answer-status accepted">✓ {{ t('acceptedStatus') }}</span>
                        <span class="pick-radio" aria-hidden="true">{{ selectedAcceptedId === answer.playerId ? '✓' : '' }}</span>
                    </button>
                </div>
            </template>

            <template v-else>
                <div class="pick-label">{{ t('playersAnswers') }}</div>
                <div class="player-pick-list">
                    <div v-for="answer in answerRows" :key="answer.playerId" class="answer-row"
                        :class="answer.statusClass">
                        <span class="avatar-dot" :style="{ backgroundColor: answer.player?.color ?? '#7e877e' }">
                            {{ initial(answer.player?.name ?? '?') }}
                        </span>
                        <div class="player-pick-info">
                            <b>{{ answer.player?.name ?? answer.playerId }}</b>
                            <small>{{ answer.hint }}</small>
                        </div>
                        <span class="answer-status" :class="answer.statusClass">{{ answer.status }}</span>
                    </div>
                </div>
                <div v-if="autoAccepted" class="auto-result">
                    <span class="auto-result-icon" aria-hidden="true">✓</span>
                    <div>
                        <b>{{ t('autoCompleted') }}</b>
                        <small>{{ t('autoCompletedHint', { player: acceptedAnswers[0]?.player?.name ?? '' }) }}</small>
                    </div>
                </div>
            </template>

            <div class="cg-modal-actions">
                <template v-if="isChoosing">
                    <button type="button" class="cg-btn cg-btn-secondary" :disabled="submitted" @click="cancel">
                        {{ t('cancelExchange') }}
                    </button>
                    <button type="button" class="cg-btn cg-btn-primary" :disabled="submitted || !selectedAcceptedId"
                        @click="confirm">
                        {{ t('completeExchange', { player: selectedPlayerName }) }}
                    </button>
                </template>
                <template v-else-if="acceptedAnswers.length === 1">
                    <button type="button" class="cg-btn cg-btn-secondary" :disabled="submitted" @click="cancel">
                        {{ t('cancelExchange') }}
                    </button>
                    <button type="button" class="cg-btn cg-btn-primary" :disabled="submitted" @click="confirmSingle">
                        {{ t('completeExchange', { player: acceptedAnswers[0]?.player?.name ?? '' }) }}
                    </button>
                </template>
                <button v-else type="button" class="cg-btn cg-btn-secondary" :disabled="submitted" @click="cancel">
                    {{ allRejected ? t('close') : t('cancelExchange') }}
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
    type CatanPlayerTradeOffer
} from '../domain';
import { resourcesImages } from './graphics';

const { t } = useI18n({
    locale: 'en',
    messages: {
        en: {
            kicker: 'Trade answers',
            title: 'Trade answers',
            youGive: 'You give',
            youGet: 'You get',
            waitingTitle: 'Waiting for players to answer',
            waitingText: 'Once everyone answers, the exchange will complete automatically if only one player accepted, or you can choose a partner if several accepted.',
            chooseTitle: 'Who should complete the exchange?',
            chooseText: 'Several players accepted — choose who to trade with.',
            acceptedTitle: '{player} accepted the exchange',
            acceptedText: 'Only one player accepted, so the trade completes automatically.',
            partialAcceptedText: '{player} accepted — you can complete now or wait for the others.',
            rejectedTitle: 'Offer rejected',
            rejectedText: 'All players rejected the offer.',
            playersAnswers: 'Players answers',
            acceptedPlayers: 'Players who accepted',
            acceptedDeal: 'Ready to trade',
            acceptedStatus: 'Accepted',
            waitingStatus: 'Waiting',
            rejectedStatus: 'Rejected',
            waitingHint: 'Waiting for an answer',
            acceptedHint: 'Accepted the offer',
            rejectedHint: 'Rejected the offer',
            autoCompleted: 'The exchange completed automatically',
            autoCompletedHint: 'Only {player} accepted — no additional choice is needed.',
            cancelExchange: 'Cancel exchange',
            completeExchange: 'Complete exchange: {player}',
            close: 'Close',
            resources: {
                WOOD: 'Wood',
                WOOL: 'Sheep',
                GRAIN: 'Wheat',
                CLAY: 'Brick',
                ORE: 'Ore'
            }
        },
        ru: {
            kicker: 'Ответы игроков',
            title: 'Ответы игроков',
            youGive: 'Вы отдаёте',
            youGet: 'Вы получаете',
            waitingTitle: 'Ожидание ответа игроков',
            waitingText: 'Когда ответят все, обмен завершится автоматически, если согласился один игрок, или вы выберете партнёра, если согласились несколько.',
            chooseTitle: 'С кем завершить обмен?',
            chooseText: 'Согласились несколько игроков — выберите, с кем провести сделку.',
            acceptedTitle: '{player} принял обмен',
            acceptedText: 'Согласился только один игрок — сделка завершается автоматически.',
            partialAcceptedText: '{player} согласился — можно завершить обмен сейчас или дождаться остальных.',
            rejectedTitle: 'Предложение отклонено',
            rejectedText: 'Все игроки отклонили предложение.',
            playersAnswers: 'Ответы игроков',
            acceptedPlayers: 'Согласились на обмен',
            acceptedDeal: 'Готов к обмену',
            acceptedStatus: 'Принял',
            waitingStatus: 'Ждём',
            rejectedStatus: 'Отклонил',
            waitingHint: 'Ждём ответа',
            acceptedHint: 'Принял предложение',
            rejectedHint: 'Отклонил предложение',
            autoCompleted: 'Обмен завершён автоматически',
            autoCompletedHint: 'Согласился только {player} — дополнительный выбор не нужен.',
            cancelExchange: 'Отменить обмен',
            completeExchange: 'Завершить обмен: {player}',
            close: 'Закрыть',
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
    choseTradePlayer(_playerId: string | undefined) {
        return true;
    }
});

const submitted = ref(false);
const selectedAcceptedId = ref<string | undefined>();
const autoSentKey = ref('');

const offer = computed(() => props.playerTradeOffer);

const baseVisible = computed(() => {
    if (!offer.value) {
        return false;
    }
    return offer.value.playerId === props.localPlayerId;
});

const answers = computed(() => (offer.value?.answers ?? []).map(answer => ({
    playerId: answer.playerId,
    state: answer.state,
    player: props.players.find(player => player.userId === answer.playerId)
})));

const waitingCount = computed(() => answers.value.filter(answer => answer.state === TradeAnswerState.WAITING_FOR_ANSWER).length);
const acceptedAnswers = computed(() => answers.value.filter(answer => answer.state === TradeAnswerState.ACCEPTED));

const offerKey = computed(() => {
    if (!offer.value) {
        return '';
    }
    return `${offer.value.playerId}:${offer.value.answers.map(answer => `${answer.playerId}=${answer.state}`).join(',')}`;
});

const allAnswered = computed(() => waitingCount.value === 0);
// Once at least two players accepted, the offeror can choose a partner immediately,
// without waiting for the remaining recipients to reject.
const isChoosing = computed(() => acceptedAnswers.value.length > 1);
const autoAccepted = computed(() => allAnswered.value && acceptedAnswers.value.length === 1);
const allRejected = computed(() => allAnswered.value && acceptedAnswers.value.length === 0);

const visible = computed(() => baseVisible.value && !submitted.value);

const title = computed(() => {
    if (isChoosing.value) {
        return t('chooseTitle');
    }
    if (acceptedAnswers.value.length > 0) {
        return t('acceptedTitle', { player: acceptedAnswers.value[0]?.player?.name ?? '' });
    }
    if (waitingCount.value > 0) {
        return t('waitingTitle');
    }
    return t('rejectedTitle');
});

const subtitle = computed(() => {
    if (isChoosing.value) {
        return t('chooseText');
    }
    if (acceptedAnswers.value.length > 0) {
        const player = acceptedAnswers.value[0]?.player?.name ?? '';
        return allAnswered.value
            ? t('acceptedText')
            : t('partialAcceptedText', { player });
    }
    if (waitingCount.value > 0) {
        return t('waitingText');
    }
    return t('rejectedText');
});

const answerRows = computed(() => answers.value.map(answer => {
    const statusClass = answer.state === TradeAnswerState.ACCEPTED
        ? 'accepted'
        : answer.state === TradeAnswerState.REJECTED ? 'rejected' : 'waiting';
    return {
        ...answer,
        statusClass,
        status: statusClass === 'accepted'
            ? `✓ ${t('acceptedStatus')}`
            : statusClass === 'rejected' ? `✕ ${t('rejectedStatus')}` : t('waitingStatus'),
        hint: statusClass === 'accepted'
            ? t('acceptedHint')
            : statusClass === 'rejected' ? t('rejectedHint') : t('waitingHint')
    };
}));

const offeredTokens = computed(() => {
    if (!offer.value) {
        return [] as [CatanResourceType, number][];
    }
    return recordEntries(offer.value.offered)
        .filter(([, count]) => count > 0) as [CatanResourceType, number][];
});

const requiredTokens = computed(() => {
    if (!offer.value) {
        return [] as [CatanResourceType, number][];
    }
    return recordEntries(offer.value.required)
        .filter(([, count]) => count > 0) as [CatanResourceType, number][];
});

const selectedPlayerName = computed(() => {
    return acceptedAnswers.value.find(answer => answer.playerId === selectedAcceptedId.value)?.player?.name ?? '';
});

const resourceName = (type: CatanResourceType) => t(`resources.${type}`);
const initial = (name: string) => (name || '?').trim().slice(0, 1).toUpperCase();

watch(offerKey, () => {
    submitted.value = false;
    autoSentKey.value = '';
});

watch([baseVisible, waitingCount, acceptedAnswers, offerKey], () => {
    if (!baseVisible.value) {
        return;
    }
    if (acceptedAnswers.value.length > 0
        && !acceptedAnswers.value.some(answer => answer.playerId === selectedAcceptedId.value)) {
        selectedAcceptedId.value = acceptedAnswers.value[0]?.playerId;
    }
    if (autoAccepted.value && autoSentKey.value !== offerKey.value) {
        autoSentKey.value = offerKey.value;
        submitted.value = true;
        emit('choseTradePlayer', acceptedAnswers.value[0]?.playerId);
    }
}, { immediate: true });

function cancel() {
    if (submitted.value) {
        return;
    }
    submitted.value = true;
    emit('choseTradePlayer', undefined);
}

function confirm() {
    if (submitted.value || !selectedAcceptedId.value) {
        return;
    }
    submitted.value = true;
    emit('choseTradePlayer', selectedAcceptedId.value);
}

function confirmSingle() {
    if (submitted.value || acceptedAnswers.value.length !== 1) {
        return;
    }
    submitted.value = true;
    emit('choseTradePlayer', acceptedAnswers.value[0]?.playerId);
}
</script>
