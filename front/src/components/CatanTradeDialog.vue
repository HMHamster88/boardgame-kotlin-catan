<template>
    <div v-if="visible" class="cg-overlay" @click.self="close(false)">
        <section class="cg-modal cg-modal-wide" role="dialog" aria-modal="true" :aria-label="t('title')">
            <button type="button" class="cg-modal-close" :aria-label="t('cancel')" @click="close(false)">×</button>
            <div class="cg-modal-kicker">{{ t('kicker') }}</div>
            <h2>{{ t('title') }}</h2>
            <p>{{ t('description') }}</p>

            <div class="cg-segmented" role="group" :aria-label="t('typeLabel')">
                <button type="button" :class="{ active: deal.type === CatanTradeType.BANK }"
                    @click="setTradeType(CatanTradeType.BANK)">
                    <b>{{ t('bank') }}</b>
                    <small>{{ t('bankHint') }}</small>
                </button>
                <button type="button" :class="{ active: deal.type === CatanTradeType.PLAYER }"
                    @click="setTradeType(CatanTradeType.PLAYER)">
                    <b>{{ t('players') }}</b>
                    <small>{{ t('playersHint') }}</small>
                </button>
            </div>

            <div v-if="deal.type === CatanTradeType.PLAYER" class="recipient-picker">
                <div class="recipient-head">
                    <b>{{ t('recipientsLabel') }}</b>
                    <small>{{ recipientHint }}</small>
                </div>
                <div class="recipient-list">
                    <button v-for="player in recipients" :key="player.userId" type="button" class="recipient-chip"
                        :class="{ selected: selectedRecipientIds.includes(player.userId) }"
                        :aria-pressed="selectedRecipientIds.includes(player.userId)" :title="t('toggleRecipient')"
                        @click="toggleRecipient(player.userId)">
                        <span class="mini-avatar" :style="{ backgroundColor: player.color }">{{ initial(player.name) }}</span>
                        <span>{{ player.name }}</span>
                        <span class="check" aria-hidden="true">✓</span>
                    </button>
                </div>
            </div>

            <div class="trade-panels">
                <div class="trade-col">
                    <div class="trade-col-head">
                        <b>{{ t('youGive') }}</b>
                        <small>{{ t('myOffer') }}</small>
                    </div>
                    <div class="trade-res-list">
                        <div v-for="resource in resourceTypes" :key="`offer-${resource}`" class="trade-res-row">
                            <div class="trade-res-info">
                                <img :src="resourcesImages[resource]" :alt="resourceName(resource)">
                                <span>
                                    <b>{{ resourceName(resource) }}</b>
                                    <small>{{ t('inHand', { count: availableResources[resource] ?? 0 }) }}</small>
                                </span>
                            </div>
                            <span v-if="deal.type === CatanTradeType.BANK" class="rate-pill">{{ priceOf(resource) }}:1</span>
                            <div class="stepper">
                                <button type="button" :aria-label="t('decrease', { resource: resourceName(resource) })"
                                    :disabled="(deal.offered[resource] ?? 0) <= 0"
                                    @click="changeOffered(resource, -1)">−</button>
                                <b>{{ deal.offered[resource] ?? 0 }}</b>
                                <button type="button" :aria-label="t('increase', { resource: resourceName(resource) })"
                                    :disabled="(deal.offered[resource] ?? 0) + offerStep(resource) > (availableResources[resource] ?? 0)"
                                    @click="changeOffered(resource, 1)">+</button>
                            </div>
                        </div>
                    </div>
                </div>

                <span class="trade-builder-arrow" aria-hidden="true">⇄</span>

                <div class="trade-col want">
                    <div class="trade-col-head">
                        <b>{{ t('youGet') }}</b>
                        <small>{{ t('iWant') }}</small>
                    </div>
                    <div class="trade-res-list">
                        <div v-for="resource in resourceTypes" :key="`want-${resource}`" class="trade-res-row">
                            <div class="trade-res-info">
                                <img :src="resourcesImages[resource]" :alt="resourceName(resource)">
                                <span>
                                    <b>{{ resourceName(resource) }}</b>
                                    <small>{{ t('requested') }}</small>
                                </span>
                            </div>
                            <div class="stepper">
                                <button type="button" :aria-label="t('decrease', { resource: resourceName(resource) })"
                                    :disabled="(deal.required[resource] ?? 0) <= 0"
                                    @click="changeRequired(resource, -1)">−</button>
                                <b>{{ deal.required[resource] ?? 0 }}</b>
                                <button type="button" :aria-label="t('increase', { resource: resourceName(resource) })"
                                    :disabled="(deal.required[resource] ?? 0) >= 99"
                                    @click="changeRequired(resource, 1)">+</button>
                            </div>
                        </div>
                    </div>
                </div>
            </div>

            <p class="trade-msg" :class="{ bad: !validation.ok }">{{ validation.message }}</p>

            <div class="cg-modal-actions">
                <button type="button" class="cg-btn cg-btn-secondary" @click="close(false)">{{ t('cancel') }}</button>
                <button type="button" class="cg-btn cg-btn-primary" :disabled="!validation.ok" @click="close(true)">
                    {{ deal.type === CatanTradeType.BANK ? t('exchangeBank') : t('sendOffer') }}
                </button>
            </div>
        </section>
    </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue';
import { useI18n } from 'vue-i18n';
import type { Player } from 'boardgame-web-common';
import {
    CatanResourceType,
    CatanTradeType,
    checkDeal,
    getAllResourcesCount,
    initResourcePrices,
    initResources,
    type CatanResourcePrices,
    type CatanResources,
    type CatanTradeDeal
} from '../domain';
import { resourcesImages } from './graphics';

interface CatanTradeDialogResult {
    deal: CatanTradeDeal
    recipientIds: string[]
}

const { t } = useI18n({
    locale: 'en',
    messages: {
        en: {
            kicker: 'Resource exchange',
            title: 'What to exchange?',
            description: 'Choose what to give and what to get. With the bank your harbour rates apply; with players the exchange is free-form.',
            typeLabel: 'Trade type',
            bank: 'With bank',
            bankHint: 'Harbour rates: 2:1, 3:1 or 4:1',
            players: 'With players',
            playersHint: 'Any amount of resources',
            recipientsLabel: 'Send offer to',
            recipientsDefault: 'All players are selected by default',
            recipientsNone: 'Nobody selected',
            recipientsCount: '{count} selected',
            toggleRecipient: 'Toggle recipient',
            youGive: 'You give',
            youGet: 'You get',
            myOffer: 'My offer',
            iWant: 'I want',
            inHand: 'in hand: {count}',
            requested: 'requested',
            decrease: 'Decrease: {resource}',
            increase: 'Increase: {resource}',
            cancel: 'Cancel',
            exchangeBank: 'Trade with bank',
            sendOffer: 'Send offer',
            chooseBoth: 'Choose the resources to give and the resources you want to receive.',
            bankMultiple: 'With the bank resources are given in multiples of the exchange rate (2:1, 3:1 or 4:1).',
            bankMismatch: 'The bank gives {units} for this offer — request exactly that many (now {requested}).',
            notEnough: 'You do not have enough resources for this offer.',
            chooseRecipients: 'Choose at least one player to send the offer to.',
            bankReady: 'Bank deal is ready: {offered} → {requested}.',
            offerReadyAll: 'Offer is ready: {offer}. Recipients: all players.',
            offerReadySome: 'Offer is ready: {offer}. Recipients: {names}.',
            resourceWord: 'resources',
            resources: {
                WOOD: 'Wood',
                WOOL: 'Sheep',
                GRAIN: 'Wheat',
                CLAY: 'Brick',
                ORE: 'Ore'
            }
        },
        ru: {
            kicker: 'Ресурсный обмен',
            title: 'Что обменять?',
            description: 'Выберите, что отдать и что получить. С банком действуют цены ваших портов, с игроками — свободный обмен.',
            typeLabel: 'Тип обмена',
            bank: 'С банком',
            bankHint: 'По цене портов: 2:1, 3:1 или 4:1',
            players: 'С игроками',
            playersHint: 'Любое количество ресурсов',
            recipientsLabel: 'Кому отправить предложение',
            recipientsDefault: 'По умолчанию выбраны все игроки',
            recipientsNone: 'Никто не выбран',
            recipientsCount: 'Выбрано игроков: {count}',
            toggleRecipient: 'Выбрать получателя',
            youGive: 'Вы отдаёте',
            youGet: 'Вы получаете',
            myOffer: 'Моё предложение',
            iWant: 'Я хочу',
            inHand: 'на руке {count}',
            requested: 'запрос',
            decrease: 'Уменьшить: {resource}',
            increase: 'Увеличить: {resource}',
            cancel: 'Отмена',
            exchangeBank: 'Обменять в банке',
            sendOffer: 'Отправить предложение',
            chooseBoth: 'Выберите ресурсы, которые отдаёте, и ресурсы, которые хотите получить.',
            bankMultiple: 'С банком ресурсы отдают кратно цене обмена (2:1, 3:1 или 4:1).',
            bankMismatch: 'За такой обмен банк даёт {units}. Запросите столько же — сейчас выбрано {requested}.',
            notEnough: 'На руке недостаточно ресурсов для такого предложения.',
            chooseRecipients: 'Выберите хотя бы одного игрока, кому отправить предложение.',
            bankReady: 'Сделка с банком готова: {offered} → {requested}.',
            offerReadyAll: 'Предложение готово: {offer}. Получатели: все игроки.',
            offerReadySome: 'Предложение готово: {offer}. Получатели: {names}.',
            resourceWord: 'ресурсов',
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

const resourceTypes = Object.values(CatanResourceType);

const visible = ref(false);
const deal = ref<CatanTradeDeal>(createDeal(CatanTradeType.BANK));
const availableResources = ref<CatanResources>(initResources({}));
const resourcePrices = ref<CatanResourcePrices>(initResourcePrices({}, 4));
const recipients = ref<Player[]>([]);
const selectedRecipientIds = ref<string[]>([]);

let resolveOpen: ((result: CatanTradeDialogResult | undefined) => void) | undefined;

const resourceName = (type: CatanResourceType) => t(`resources.${type}`);
const priceOf = (type: CatanResourceType) => resourcePrices.value[type] || 4;
const initial = (name: string) => (name || '?').trim().slice(0, 1).toUpperCase();

const recipientsAllSelected = computed(() =>
    recipients.value.length > 0 && selectedRecipientIds.value.length === recipients.value.length);

const recipientHint = computed(() => {
    if (selectedRecipientIds.value.length === 0) {
        return t('recipientsNone');
    }
    if (recipientsAllSelected.value) {
        return t('recipientsDefault');
    }
    return t('recipientsCount', { count: selectedRecipientIds.value.length });
});

const validation = computed<{ ok: boolean; message: string }>(() => {
    const offeredTotal = getAllResourcesCount(deal.value.offered);
    const requiredTotal = getAllResourcesCount(deal.value.required);
    if (offeredTotal === 0 || requiredTotal === 0) {
        return { ok: false, message: t('chooseBoth') };
    }
    for (const resource of resourceTypes) {
        if ((deal.value.offered[resource] ?? 0) > (availableResources.value[resource] ?? 0)) {
            return { ok: false, message: t('notEnough') };
        }
    }
    if (deal.value.type === CatanTradeType.BANK) {
        let units = 0;
        for (const resource of resourceTypes) {
            const count = deal.value.offered[resource] ?? 0;
            if (count === 0) {
                continue;
            }
            const price = priceOf(resource);
            if (count % price !== 0) {
                return { ok: false, message: t('bankMultiple') };
            }
            units += count / price;
        }
        if (units !== requiredTotal) {
            return { ok: false, message: t('bankMismatch', { units, requested: requiredTotal }) };
        }
        return {
            ok: checkDeal(deal.value, resourcePrices.value, availableResources.value),
            message: t('bankReady', { offered: offeredTotal, requested: requiredTotal })
        };
    }
    if (selectedRecipientIds.value.length === 0) {
        return { ok: false, message: t('chooseRecipients') };
    }
    const names = recipients.value
        .filter(player => selectedRecipientIds.value.includes(player.userId))
        .map(player => player.name)
        .join(', ');
    return {
        ok: checkDeal(deal.value, resourcePrices.value, availableResources.value),
        message: recipientsAllSelected.value
            ? t('offerReadyAll', { offer: formatDeal(deal.value) })
            : t('offerReadySome', { offer: formatDeal(deal.value), names })
    };
});

function createDeal(type: CatanTradeType): CatanTradeDeal {
    return {
        type,
        offered: initResources({}),
        required: initResources({})
    };
}

function formatDeal(value: CatanTradeDeal) {
    const describe = (resources: CatanResources) => {
        const entries = resourceTypes
            .filter(resource => (resources[resource] ?? 0) > 0)
            .map(resource => `${resourceName(resource)} ×${resources[resource]}`);
        return entries.join(' + ');
    };
    return `${describe(value.offered)} → ${describe(value.required)}`;
}

function resetCounts() {
    deal.value.offered = initResources({});
    deal.value.required = initResources({});
}

function selectAllRecipients() {
    selectedRecipientIds.value = recipients.value.map(player => player.userId);
}

function setTradeType(type: CatanTradeType) {
    if (deal.value.type === type) {
        return;
    }
    deal.value.type = type;
    resetCounts();
    if (type === CatanTradeType.PLAYER) {
        selectAllRecipients();
    }
}

function toggleRecipient(playerId: string) {
    if (selectedRecipientIds.value.includes(playerId)) {
        selectedRecipientIds.value = selectedRecipientIds.value.filter(id => id !== playerId);
        return;
    }
    selectedRecipientIds.value = recipients.value
        .filter(player => player.userId === playerId || selectedRecipientIds.value.includes(player.userId))
        .map(player => player.userId);
}

function offerStep(resource: CatanResourceType) {
    return deal.value.type === CatanTradeType.BANK ? priceOf(resource) : 1;
}

function changeOffered(resource: CatanResourceType, direction: 1 | -1) {
    const current = deal.value.offered[resource] ?? 0;
    const step = offerStep(resource);
    const max = availableResources.value[resource] ?? 0;
    if (direction < 0) {
        deal.value.offered[resource] = current <= step ? 0 : current - step;
        return;
    }
    if (current + step <= max) {
        deal.value.offered[resource] = current + step;
    }
}

function changeRequired(resource: CatanResourceType, direction: 1 | -1) {
    const current = deal.value.required[resource] ?? 0;
    deal.value.required[resource] = Math.max(0, Math.min(99, current + direction));
}

function open(
    availableResourcesParam: CatanResources,
    resourcePricesParam: CatanResourcePrices,
    recipientsParam: Player[]
): Promise<CatanTradeDialogResult | undefined> {
    if (resolveOpen) {
        resolveOpen(undefined);
        resolveOpen = undefined;
    }
    availableResources.value = availableResourcesParam;
    resourcePrices.value = resourcePricesParam;
    recipients.value = recipientsParam;
    resetCounts();
    if (deal.value.type === CatanTradeType.PLAYER) {
        selectAllRecipients();
    } else {
        selectedRecipientIds.value = recipientsParam.map(player => player.userId);
    }
    visible.value = true;
    return new Promise(resolve => {
        resolveOpen = resolve;
    });
}

function close(save: boolean) {
    if (save && !validation.value.ok) {
        return;
    }
    let result: CatanTradeDialogResult | undefined;
    if (save) {
        result = {
            deal: {
                type: deal.value.type,
                offered: initResources({ ...deal.value.offered }),
                required: initResources({ ...deal.value.required })
            },
            recipientIds: deal.value.type === CatanTradeType.PLAYER
                ? recipients.value
                    .filter(player => selectedRecipientIds.value.includes(player.userId))
                    .map(player => player.userId)
                : []
        };
    }
    visible.value = false;
    const resolve = resolveOpen;
    resolveOpen = undefined;
    resolve?.(result);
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
