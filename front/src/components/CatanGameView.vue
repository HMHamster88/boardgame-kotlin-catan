<template>
    <div class="catan-game">
        <div class="catan-board-column">
            <div class="catan-public-supply" :aria-label="t('publicSupplyAria')">
                <div class="supply-head">
                    <span class="supply-icon" aria-hidden="true">
                        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                            <circle cx="9" cy="8" r="3.1" />
                            <path d="M3.2 19v-1.2A4.3 4.3 0 0 1 7.5 13.5h3A4.3 4.3 0 0 1 14.8 17.8V19" />
                            <path d="M15.6 5.3a3.1 3.1 0 0 1 0 5.4M17.3 13.8a4.3 4.3 0 0 1 3.5 4.2V19" />
                        </svg>
                    </span>
                    <div class="supply-labels">
                        <b>{{ t('publicSupplyTitle') }}</b>
                        <small>{{ t('publicSupplyHint') }}</small>
                    </div>
                    <span class="supply-sum" :title="t('publicSupplyAria')">Σ <b>{{ onHandResourcesTotal }}</b> {{ t('total') }}</span>
                </div>
                <div class="supply-items">
                    <span v-for="resource in resourceTypes" :key="resource" class="supply-item"
                        :title="resourceName(resource)">
                        <img :src="resourcesImages[resource]" :alt="resourceName(resource)">
                        <span>{{ gameState.onHandResources[resource] ?? 0 }}</span>
                    </span>
                </div>
            </div>

            <section class="catan-board-frame" :aria-label="t('boardLabel')">
                <CatanBoardView v-if="gameState.field" :field="gameState.field" @road-overlay-click="roadOverlayClick"
                    :highlight-vertices="highlightVertices" :highlight-edges="highlightEdges"
                    :longest-road="gameState.longestRoad" :players="game.players"
                    @intersection-overlay-click="intersectionOverlayClick" @hex-click="hexClick"
                    :all-dice-value="allDiceValue">
                </CatanBoardView>
                <div class="catan-board-chip" :class="boardChipClass">
                    <span class="dot" aria-hidden="true"></span>
                    <span class="chip-text">{{ boardChipText }}</span>
                </div>
            </section>
        </div>

        <aside class="catan-hud">
            <section class="cg-card turn-card">
                <div class="cg-kicker">{{ turnKicker }}</div>
                <h2>{{ turnTitle }}</h2>
                <p class="turn-hint">{{ turnHint }}</p>
                <div class="dice-row" :class="{ 'can-roll': canRollDices }" @click="rollDices">
                    <Dice color="#ee3232" :size="40" :result="dices.redDice" />
                    <Dice color="#FFFF00" :size="40" :result="dices.yellowDice" />
                    <span class="dice-total">Σ <b>{{ allDiceValue }}</b></span>
                    <span class="dice-note" :class="{ roll: canRollDices, hot: allDiceValue === 7 }">{{ diceNote }}</span>
                </div>
            </section>

            <section v-if="showActionsCard" class="cg-card build-card"
                :class="{ 'is-locked': !isLocalPlayerTurn || needToDiscardCards }">
                <div class="cg-card-head">
                    <h3>{{ t('actions') }}</h3>
                    <small>{{ buildHeaderHint }}</small>
                </div>

                <div v-if="showEmbarkButton" class="embark-panel">
                    <p>{{ t('embarkHint') }}</p>
                    <button type="button" class="cg-btn cg-btn-soft" :disabled="!canEmbark" @click="embark">
                        {{ t('embark') }}
                    </button>
                </div>

                <template v-else>
                    <div class="build-grid">
                        <button v-for="item in buyItems" :key="item.type" type="button" class="build-btn"
                            :class="{ active: buildItemType === item.type }" :disabled="!canBuyItem(item)"
                            @click="buyItemClick(item)">
                            <span class="build-line">
                                <span class="build-icon"><BuyItemIcon :type="item.type" :color="localPlayer?.color ?? '#888888'" /></span>
                                <span class="build-name">{{ t(`buyItems.${item.type}`) }}</span>
                                <span class="build-count">{{ availableBuyItems?.[item.type] == undefined ? '∞' : availableBuyItems[item.type] }}</span>
                            </span>
                            <span class="build-cost">
                                <span v-for="[resource, count] in costEntries(item.resources)" :key="resource" class="cost-item">
                                    <img :src="resourcesImages[resource]" :alt="resourceName(resource)">
                                    <span>{{ count }}</span>
                                </span>
                            </span>
                        </button>
                    </div>

                    <div class="cg-actions-row">
                        <button type="button" class="cg-btn cg-btn-secondary" :disabled="!canTrade" @click="trade">
                            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                                <path d="M4 8h15l-3-3M20 16H5l3 3" />
                            </svg>
                            {{ t('trade') }}
                        </button>
                        <button type="button" class="cg-btn cg-btn-primary" :disabled="!canEndTurn" @click="endTurn">
                            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                                <circle cx="12" cy="12" r="8" />
                                <path d="M9 9l6 3-6 3V9Z" fill="currentColor" stroke="none" />
                            </svg>
                            {{ t('endTurn') }}
                        </button>
                    </div>

                    <p class="build-tip">{{ buildTip }}</p>

                    <div class="cg-toggle-line">
                        <span>{{ t('showSettlementBuildPlaces') }}</span>
                        <button type="button" class="cg-switch" :class="{ on: showSettlementBuildPlaces }"
                            :aria-pressed="showSettlementBuildPlaces" :aria-label="t('showSettlementBuildPlaces')"
                            @click="showSettlementBuildPlaces = !showSettlementBuildPlaces">
                            <span></span>
                        </button>
                    </div>
                </template>
            </section>

            <section v-if="needToDiscardCards" class="cg-card discard-card">
                <div class="cg-kicker">{{ t('discardKicker') }}</div>
                <h2>{{ t('discardTitle', { count: playerPrivateState?.discardCardsCount ?? 0 }) }}</h2>
                <p>{{ t('discardHint') }}</p>
                <button type="button" class="cg-btn cg-btn-primary" :disabled="!discardCardsEnabled" @click="discardCards">
                    {{ t('discardButton', { selected: selectedResourcesTotal, count: playerPrivateState?.discardCardsCount ?? 0 }) }}
                </button>
            </section>

            <CatanPlayerCards v-if="playerPrivateState && playerPrivateState.resources" v-model="selectedResorceCards"
                :resources="playerPrivateState.resources" :development-cards="playerPrivateState.developmentCards"
                :special-cards-summary="specialCardsSummary"
                :opened-development-cards="publicPlayerState?.openedDevelopmentCards ?? []"
                :is-local-player-turn="isLocalPlayerTurn" :discard-count="playerPrivateState.discardCardsCount"
                @use-dev-card="useDevCard">
            </CatanPlayerCards>

            <section v-if="isSpectator" class="cg-card spectator-card">
                <div class="spectator-head">
                    <span class="eye-icon" aria-hidden="true">
                        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                            <path d="M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12Z" />
                            <circle cx="12" cy="12" r="2.8" />
                        </svg>
                    </span>
                    <b>{{ t('spectatorTitle') }}</b>
                </div>
                <p>{{ t('spectatorText') }}</p>
            </section>
        </aside>

        <SelectPlayersDialog ref="selectPlayesDialog"></SelectPlayersDialog>
        <CatanTradeDialog ref="tradeDialog"></CatanTradeDialog>
        <PlayerTradeOfferDialog v-if="gameState.playerTradeOffer && localPlayer && playerPrivateState"
            :available-resources="playerPrivateState.resources" :players="game.players"
            :player-trade-offer="gameState.playerTradeOffer" :local-player-id="localPlayer?.userId ?? ''"
            @result="playerTradeOfferResult">
        </PlayerTradeOfferDialog>
        <TradeOfferAnswerDialog v-if="gameState.playerTradeOffer && localPlayer && playerPrivateState"
            :players="game.players" :player-trade-offer="gameState.playerTradeOffer"
            :local-player-id="localPlayer?.userId ?? ''" @chose-trade-player="choseTradePlayer">
        </TradeOfferAnswerDialog>
    </div>
</template>

<script setup lang="ts">
import '../styles/catan.css';
import { computed, ref, useTemplateRef, watch, type PropType } from 'vue';
import { useI18n } from 'vue-i18n';
import {
    distinct,
    findByCoords,
    GameStatusEnum,
    getEdgeNeighborhoodsPositions,
    getEdgeVerticesPositions,
    getHexVerticesPositions,
    getVertexEdgesPositions,
    getVertexNeighborhoodsPositions,
    recordEntries,
    removeElement,
    toCoordsArray,
    Vector2D,
    type Game,
    type GameAction,
    type Player,
    type Vector2DLike
} from 'boardgame-web-common';
import { SelectPlayersDialog } from 'boardgame-web-common/front';
import {
    buyItemToIntersectionObject,
    CatanBuyItemType,
    CatanDiceValue,
    catanEmbarkPhases,
    CatanGamePhase,
    CatanIntersectionObjectType,
    CatanResourceType,
    getAllResourcesCount,
    getAvailableBuyItems,
    getBuyItems,
    getPlayerPrices,
    initResources,
    type CatanBuildIntObjectAction,
    type CatanBuildRoadAction,
    type CatanBuyDevelopmentCardAction,
    type CatanBuyItem,
    type CatanDices,
    type CatanDiscardResourceCards,
    type CatanEmbarkAction,
    type CatanEndTurnAction,
    type CatanIntersection,
    type CatanMoveRobberAction,
    type CatanPlayerPrivateState,
    type CatanPublicGameState,
    type CatanResources,
    type CatanRoad,
    type CatanRollDicesAction,
    type CatanTerrainHex,
    type CatanTradeAction,
    type CatanTradeCloseAction,
    type CatanTradeResponseAction,
    type CatanUseDevelopmentCardAction
} from '../domain';
import BuyItemIcon from './BuyItemIcon.vue';
import CatanBoardView from './CatanBoardView.vue';
import CatanPlayerCards from './CatanPlayerCards.vue';
import CatanTradeDialog from './CatanTradeDialog.vue';
import Dice from './Dice.vue';
import { resourcesImages } from './graphics';
import PlayerTradeOfferDialog from './PlayerTradeOfferDialog.vue';
import TradeOfferAnswerDialog from './TradeOfferAnswerDialog.vue';

const { t } = useI18n({
    locale: 'en',
    messages: {
        en: {
            buy: 'Buy',
            trade: 'Trade',
            actions: 'Actions',
            buyItems: {
                ROAD: 'Road',
                SETTLEMENT: 'Settlement',
                CITY: 'City',
                DEVELOPMENT_CARD: 'Development card'
            },
            endTurn: 'End turn',
            embark: 'Embark',
            press: 'Press',
            status: {
                localPlayer: {
                    EMBARK_FIRST: 'Place first settlement and road',
                    EMBARK_SECOND: 'Place second settlement and road',
                    THROWING_DICE: 'Your turn. Roll the dice',
                    PLAYER_TURN: 'Your turn',
                    DISCARD_CARDS_7: '7 rolled — discard {count} cards',
                    MOVE_ROBBER: 'Choose a new place for the robber'
                },
                notLocalPlayer: {
                    EMBARK_FIRST: '{player} is choosing an embark place',
                    EMBARK_SECOND: '{player} is choosing an embark place',
                    THROWING_DICE: '{player} is rolling the dice',
                    PLAYER_TURN: '{player} is taking their turn',
                    DISCARD_CARDS_7: '7 rolled — players are discarding cards',
                    MOVE_ROBBER: '{player} is choosing a new place for the robber'
                }
            },
            build: {
                ROAD: 'Choose a place for the road',
                SETTLEMENT: 'Choose a place for the settlement',
                CITY: 'Choose a settlement to upgrade'
            },
            discardCards: 'Discard cards',
            onHandResources: 'Players on hand resources',
            showSettlementBuildPlaces: 'Settlement build places',
            gameFinished: 'Game finished',
            boardLabel: 'Catan board',
            publicSupplyAria: 'Resources in the hands of all players',
            publicSupplyTitle: 'Players’ resources in hand',
            publicSupplyHint: 'Combined across all players, not just you',
            total: 'total',
            yourTurn: 'Your turn',
            turnOf: '{player}’s turn',
            spectator: 'Spectator',
            turnTitleLocal: 'Build, trade or end your turn',
            turnTitleOther: '{player} is taking their turn',
            turnTitleFinished: 'Game finished',
            boardChipLocal: 'Your turn · {player}',
            boardChipOther: '{player}’s turn',
            boardChipSpectator: 'Watching · {player}’s turn',
            chooseAction: 'Choose an action',
            noActions: 'Unavailable',
            buildTipDefault: 'Click an action to highlight valid places on the board.',
            buildTipChoose: 'Choose a place on the board: {item}. Click the action again to cancel.',
            buildTipFree: 'Free build: {item}. Choose a place on the board.',
            buildTipCount: 'Available by resources: {count} of 4.',
            rollHint: 'Click the dice to roll.',
            rollWaitHint: 'Waiting for the dice roll.',
            noTurnHint: 'Wait for the turn to finish — actions are unavailable for now.',
            discardKicker: 'Discard after 7',
            discardTitle: 'Discard {count} cards',
            discardHint: 'Select the needed resources in “Your hand” and confirm the discard.',
            discardButton: 'Discard cards ({selected}/{count})',
            discardWaitHint: 'Players are discarding cards after a 7.',
            robberLocalHint: 'Click a hex to move the robber there.',
            robberOtherHint: '{player} is choosing a new place for the robber.',
            embarkHint: 'Place your settlement and road on the highlighted spots, then confirm embark.',
            spectatorTurnHint: 'You are watching the game as a spectator.',
            spectatorTitle: 'Spectator mode',
            spectatorText: 'You can see the board, public resource totals and turn status. Private cards, trading and actions are unavailable — you can follow the game safely.',
            diceNotRolled: 'Not rolled',
            diceRoll: 'Roll',
            diceRolled: 'Rolled',
            diceSumSeven: 'Sum 7',
            resources: {
                WOOD: 'Wood',
                WOOL: 'Sheep',
                GRAIN: 'Wheat',
                CLAY: 'Brick',
                ORE: 'Ore'
            }
        },
        ru: {
            buy: 'Купить',
            trade: 'Торговля',
            actions: 'Действия',
            buyItems: {
                ROAD: 'Дорога',
                SETTLEMENT: 'Поселение',
                CITY: 'Город',
                DEVELOPMENT_CARD: 'Карта развития'
            },
            endTurn: 'Завершить ход',
            embark: 'Высадиться',
            press: 'Нажмите',
            status: {
                localPlayer: {
                    EMBARK_FIRST: 'Поставьте первое поселение и дорогу',
                    EMBARK_SECOND: 'Поставьте второе поселение и дорогу',
                    THROWING_DICE: 'Ваш ход. Кидайте кубики',
                    PLAYER_TURN: 'Ваш ход',
                    DISCARD_CARDS_7: 'Выпало 7 — нужно сбросить карты: {count} шт.',
                    MOVE_ROBBER: 'Выберите новое место для разбойника'
                },
                notLocalPlayer: {
                    EMBARK_FIRST: '{player} выбирает место посадки',
                    EMBARK_SECOND: '{player} выбирает место посадки',
                    THROWING_DICE: '{player} кидает кубики',
                    PLAYER_TURN: '{player} ходит',
                    DISCARD_CARDS_7: 'Выпало 7 — игроки сбрасывают карты',
                    MOVE_ROBBER: '{player} выбирает новое место для разбойника'
                }
            },
            build: {
                ROAD: 'Выберите место для дороги',
                SETTLEMENT: 'Выберите место для поселения',
                CITY: 'Выберите поселение для улучшения'
            },
            discardCards: 'Сбросить карты',
            onHandResources: 'Ресурсы на руках у игроков',
            showSettlementBuildPlaces: 'Показывать места поселений',
            gameFinished: 'Игра завершена',
            boardLabel: 'Поле Колонизаторов',
            publicSupplyAria: 'Ресурсы на руках у всех игроков',
            publicSupplyTitle: 'У игроков на руках',
            publicSupplyHint: 'Суммарно у всех, не только у вас',
            total: 'всего',
            yourTurn: 'Ваш ход',
            turnOf: 'Ход: {player}',
            spectator: 'Наблюдение',
            turnTitleLocal: 'Стройте, торгуйте или завершайте ход',
            turnTitleOther: '{player} ходит',
            turnTitleFinished: 'Игра завершена',
            boardChipLocal: 'Ваш ход · {player}',
            boardChipOther: '{player} ходит',
            boardChipSpectator: 'Наблюдение · {player} ходит',
            chooseAction: 'Выберите действие',
            noActions: 'Недоступно',
            buildTipDefault: 'Клик по действию подсветит подходящие места на поле.',
            buildTipChoose: 'Выберите место на поле: {item}. Кликните по действию ещё раз, чтобы отменить.',
            buildTipFree: 'Бесплатная постройка: {item}. Выберите место на поле.',
            buildTipCount: 'Доступно по ресурсам: {count} из 4.',
            rollHint: 'Нажмите на кубики, чтобы бросить.',
            rollWaitHint: 'Ожидаем бросок кубиков.',
            noTurnHint: 'Дождитесь завершения хода — действия пока недоступны.',
            discardKicker: 'Сброс при 7',
            discardTitle: 'Сбросьте {count} карты',
            discardHint: 'Отметьте нужные ресурсы в блоке «Ваша рука» и подтвердите сброс.',
            discardButton: 'Сбросить карты ({selected}/{count})',
            discardWaitHint: 'Игроки сбрасывают карты после выпадения 7.',
            robberLocalHint: 'Кликните по гексу, куда хотите переместить разбойника.',
            robberOtherHint: '{player} выбирает новое место для разбойника.',
            embarkHint: 'Поставьте поселение и дорогу на подсвеченные места, затем подтвердите высадку.',
            spectatorTurnHint: 'Вы смотрите партию как зритель.',
            spectatorTitle: 'Режим наблюдателя',
            spectatorText: 'Видны поле, общедоступные ресурсы и ход игроков. Личные карты, торговля и действия недоступны — можно спокойно следить за партией.',
            diceNotRolled: 'Не брошено',
            diceRoll: 'Бросить',
            diceRolled: 'Выпало',
            diceSumSeven: 'Сумма 7',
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

const showSettlementBuildPlaces = ref(false);
const selectedResorceCards = ref<CatanResources>(initResources({}));
const buildItemType = ref<CatanBuyItemType | undefined>();
const buyItems = ref(getBuyItems());
const tradeDialog = useTemplateRef('tradeDialog');
const selectPlayesDialog = useTemplateRef('selectPlayesDialog');
const resourceTypes = Object.values(CatanResourceType);

interface EmbarkData {
    settlement: CatanIntersection | undefined
    road: CatanRoad | undefined
}

const embarkData = ref<EmbarkData>({
    settlement: undefined,
    road: undefined
});

const emit = defineEmits<{
    (e: 'performAction', action: GameAction): void
}>();

const props = defineProps({
    game: {
        type: Object as PropType<Game>,
        required: true
    },
    gameState: {
        type: Object as PropType<CatanPublicGameState>,
        required: true
    },
    playerPrivateState: {
        type: Object as PropType<CatanPlayerPrivateState>,
        required: false
    },
    localPlayerIndex: {
        type: Number,
        required: false
    },
    gameSettings: {
        type: Object as PropType<object>,
        required: false
    },
    performActionWithResponse: {
        type: Function as PropType<(action: GameAction) => Promise<unknown>>,
        required: false
    },
    playerGameSettings: {
        type: Object as PropType<object>,
        required: false
    },
    playerGameInstaceSettings: {
        type: Object as PropType<object>,
        required: false
    },
    debug: {
        type: Boolean,
        required: false
    }
});

const resourceName = (resource: CatanResourceType) => t(`resources.${resource}`);

const localPlayer = computed(() => {
    if (props.localPlayerIndex == null) {
        return undefined;
    }
    return props.game.players[props.localPlayerIndex];
});

const publicPlayerState = computed(() => {
    if (props.localPlayerIndex == null) {
        return undefined;
    }
    return props.gameState.playersStates[props.localPlayerIndex];
});

const isLocalPlayerTurn = computed(() => {
    return props.localPlayerIndex != null && props.localPlayerIndex === props.gameState.activePlayerIndex;
});

const isSpectator = computed(() => !localPlayer.value);

const activePlayerName = computed(() => {
    const active = props.game.players[props.gameState.activePlayerIndex];
    return active?.name ?? '';
});

const isGameStarted = computed(() => props.game.status === GameStatusEnum.STARTED);
const isEmbarkPhase = computed(() => catanEmbarkPhases.includes(props.gameState.phase));

const specialCardsSummary = computed(() => props.game.players.flatMap(player => {
    const publicState = props.gameState.playersStates.find(state => state.playerId === player.userId);
    return (publicState?.specialCards ?? []).map(card => ({
        card,
        ownerName: player.name,
        ownerColor: player.color
    }));
}));

const onHandResourcesTotal = computed(() => getAllResourcesCount(props.gameState.onHandResources));

function intersectionNotEmpty(position: Vector2DLike) {
    const intersection = intersectsByCoords.value.get(position);
    if (!intersection) {
        return false;
    }
    return intersection.intersectionObjects.length > 0;
}

function intersectionNeighbourhoodsOcupated(position: Vector2DLike) {
    const neighborhoods = findByCoords(getVertexNeighborhoodsPositions(position), intersectsByCoords.value);
    return neighborhoods.some(neighborhood => neighborhood.intersectionObjects.length > 0);
}

const highlightVertices = (position: Vector2DLike): boolean => {
    if (showSettlementBuildPlaces.value) {
        return !intersectionNeighbourhoodsOcupated(position) && !intersectionNotEmpty(position);
    }

    const me = localPlayer.value;
    if (!me || !isLocalPlayerTurn.value) {
        return false;
    }
    if (isEmbarkPhase.value) {
        if (embarkData.value.settlement) {
            return false;
        }
        return !intersectionNeighbourhoodsOcupated(position) && !intersectionNotEmpty(position);
    }

    if (props.gameState.phase == CatanGamePhase.PLAYER_TURN) {
        if (buildItemType.value && [CatanBuyItemType.SETTLEMENT, CatanBuyItemType.CITY].includes(buildItemType.value)) {
            const intObjectType = buyItemToIntersectionObject(buildItemType.value);
            if (!intObjectType) {
                return false;
            }
            if (!canBuildIntObject(intObjectType, position, me.userId)) {
                return false;
            }
            return true;
        }
    }
    return false;
};

const highlightEdges = (position: Vector2DLike): boolean => {
    if (!isLocalPlayerTurn.value) {
        return false;
    }
    if (isEmbarkPhase.value) {
        if (embarkData.value.road) {
            return false;
        }
        return canEmbarkRoad(position);
    }
    if (props.gameState.phase == CatanGamePhase.PLAYER_TURN) {
        if (buildItemType.value == CatanBuyItemType.ROAD || freeBuilding.value) {
            const road = roadsByCoords.value.get(position);
            if (road) {
                return false;
            }
            if (!canBuildRoad(position)) {
                return false;
            }
            return true;
        }
    }
    return false;
};

function useDevCard(action: CatanUseDevelopmentCardAction) {
    performAction<CatanUseDevelopmentCardAction>(action);
}

function choseTradePlayer(playerId: string | undefined) {
    performAction<CatanTradeCloseAction>({
        type: 'CatanTradeCloseAction',
        playerId: playerId
    });
}

const freeBuilding = computed(() => {
    if (!props.playerPrivateState?.freeBuildings) {
        return undefined;
    }
    return props.playerPrivateState.freeBuildings[props.playerPrivateState.freeBuildings.length - 1];
});

const status = computed(() => {
    if (props.game.status == GameStatusEnum.FINISHED) {
        return t('gameFinished');
    }
    const phase = props.gameState.phase;
    if (phase == CatanGamePhase.PLAYER_TURN && isLocalPlayerTurn.value) {
        if (buildItemType.value) {
            return t('build.' + buildItemType.value as string);
        }
        if (freeBuilding.value) {
            return t('build.' + freeBuilding.value);
        }
    }

    if (phase == CatanGamePhase.DISCARD_CARDS_7) {
        if ((props.playerPrivateState?.discardCardsCount ?? 0) > 0) {
            const discardCount = (props.playerPrivateState?.discardCardsCount ?? 0) - getAllResourcesCount(selectedResorceCards.value);
            if (discardCount == 0) {
                return t('press') + ' ' + t('discardCards');
            }
            return t(`status.localPlayer.${phase}`, { count: discardCount });
        }
        return t(`status.notLocalPlayer.${phase}`);
    }
    const playerPart = isLocalPlayerTurn.value ? 'localPlayer' : 'notLocalPlayer';
    return t(`status.${playerPart}.${phase}`, { player: activePlayerName.value });
});

const turnKicker = computed(() => {
    if (props.game.status == GameStatusEnum.FINISHED) {
        return t('gameFinished');
    }
    if (isSpectator.value) {
        return t('spectator');
    }
    return isLocalPlayerTurn.value ? t('yourTurn') : t('turnOf', { player: activePlayerName.value });
});

const turnTitle = computed(() => {
    if (props.game.status == GameStatusEnum.FINISHED) {
        return t('turnTitleFinished');
    }
    if (props.gameState.phase == CatanGamePhase.PLAYER_TURN) {
        if (isLocalPlayerTurn.value) {
            const building = buildItemType.value ?? freeBuilding.value;
            if (building) {
                return t('build.' + building);
            }
            return t('turnTitleLocal');
        }
        return t('turnTitleOther', { player: activePlayerName.value });
    }
    return status.value;
});

const canRollDices = computed<boolean>(() => {
    return props.gameState.phase == CatanGamePhase.THROWING_DICE && isLocalPlayerTurn.value &&
        props.game.status == GameStatusEnum.STARTED &&
        (props.gameState.dices.redDice != CatanDiceValue.NONE && props.gameState.dices.yellowDice != CatanDiceValue.NONE);
});

const turnHint = computed(() => {
    if (props.game.status == GameStatusEnum.FINISHED) {
        return '';
    }
    if (isSpectator.value) {
        return t('spectatorTurnHint');
    }
    if (isEmbarkPhase.value) {
        return t('embarkHint');
    }
    if (props.gameState.phase == CatanGamePhase.THROWING_DICE) {
        return canRollDices.value ? t('rollHint') : t('rollWaitHint');
    }
    if (props.gameState.phase == CatanGamePhase.PLAYER_TURN) {
        if (isLocalPlayerTurn.value) {
            const building = buildItemType.value ?? freeBuilding.value;
            if (building) {
                return t('buildTipChoose', { item: t('buyItems.' + building) });
            }
            return t('buildTipDefault');
        }
        return t('noTurnHint');
    }
    if (props.gameState.phase == CatanGamePhase.DISCARD_CARDS_7) {
        return needToDiscardCards.value ? t('discardHint') : t('discardWaitHint');
    }
    if (props.gameState.phase == CatanGamePhase.MOVE_ROBBER) {
        return isLocalPlayerTurn.value
            ? t('robberLocalHint')
            : t('robberOtherHint', { player: activePlayerName.value });
    }
    return status.value;
});

const boardChipText = computed(() => {
    if (isSpectator.value) {
        return t('boardChipSpectator', { player: activePlayerName.value });
    }
    if (isLocalPlayerTurn.value) {
        return t('boardChipLocal', { player: localPlayer.value?.name ?? '' });
    }
    return t('boardChipOther', { player: activePlayerName.value });
});

const boardChipClass = computed(() => (isLocalPlayerTurn.value ? 'turn-me' : 'turn-other'));

const dices = computed<CatanDices>(() => props.gameState.dices);
const allDiceValue = computed(() => props.gameState.dices.redDice + props.gameState.dices.yellowDice);

const diceNote = computed(() => {
    if (canRollDices.value) {
        return t('diceRoll');
    }
    if (allDiceValue.value === 0) {
        return t('diceNotRolled');
    }
    if (allDiceValue.value === 7) {
        return t('diceSumSeven');
    }
    return t('diceRolled');
});

const canTrade = computed(() => {
    return isGameStarted.value && isLocalPlayerTurn.value && props.gameState.phase == CatanGamePhase.PLAYER_TURN;
});

function playerTradeOfferResult(result: boolean) {
    performAction<CatanTradeResponseAction>({
        type: 'CatanTradeResponseAction',
        accepted: result
    });
}

async function trade() {
    const me = localPlayer.value;
    if (!props.playerPrivateState || !me) {
        return;
    }
    const recipients = props.game.players.filter(player => player.userId !== me.userId);
    const result = await tradeDialog.value?.open(
        props.playerPrivateState.resources,
        getPlayerPrices(props.gameState.field, me.userId),
        recipients
    );
    if (result) {
        performAction<CatanTradeAction>({
            type: 'CatanTradeAction',
            deal: result.deal,
            recipientIds: result.recipientIds
        });
    }
}

async function hexClick(hex: CatanTerrainHex) {
    const me = localPlayer.value;
    if (props.gameState && props.gameState.phase == CatanGamePhase.MOVE_ROBBER && isLocalPlayerTurn.value && me) {
        if (!Vector2D.equals(hex.position, props.gameState.field.robberPos)) {
            const intersects = findByCoords(getHexVerticesPositions(hex.position), intersectsByCoords.value);
            const players = distinct(intersects.flatMap(intersection => intersection.intersectionObjects)
                .filter(obj => obj.type == CatanIntersectionObjectType.SETTLEMENT ||
                    obj.type == CatanIntersectionObjectType.CITY)
                .map(obj => obj.playerId)
                .filter(playerId => playerId != me.userId)
                .map(playerId => props.game.players.find(player => player.userId == playerId)!),
                player => player.userId);

            let selectedPlayerId: string | undefined;
            if (players.length == 0) {
                selectedPlayerId = undefined;
            } else if (players.length == 1) {
                selectedPlayerId = players[0]?.userId;
            } else {
                const dialogSelectedPlayers = await selectPlayesDialog.value?.open(players, false) as Player;
                if (dialogSelectedPlayers) {
                    selectedPlayerId = dialogSelectedPlayers.userId;
                } else {
                    return;
                }
            }
            performAction<CatanMoveRobberAction>({
                type: 'CatanMoveRobberAction',
                position: hex.position,
                playerToRob: selectedPlayerId
            });
        }
    }
}

const needToDiscardCards = computed(() => {
    return (props.playerPrivateState?.discardCardsCount ?? 0) > 0;
});

const selectedResourcesTotal = computed(() => getAllResourcesCount(selectedResorceCards.value));

const discardCardsEnabled = computed(() => {
    return (props.playerPrivateState?.discardCardsCount ?? 0) == selectedResourcesTotal.value;
});

function discardCards() {
    if (discardCardsEnabled.value) {
        performAction<CatanDiscardResourceCards>({
            type: 'CatanDiscardResourceCards',
            resources: selectedResorceCards.value
        });
        selectedResorceCards.value = initResources({});
    }
}

const availableBuyItems = computed(() => {
    if (!localPlayer.value) {
        return undefined;
    }
    return getAvailableBuyItems(localPlayer.value.userId, props.gameState.field);
});

function costEntries(resources: CatanResources) {
    return recordEntries(resources)
        .filter(([, count]) => count > 0) as [CatanResourceType, number][];
}

function canPayItem(item: CatanBuyItem) {
    return Object.entries(item.resources).every(([resource, count]) => {
        return (props.playerPrivateState?.resources[resource as CatanResourceType] ?? 0) >= count;
    });
}

const canBuy = computed<boolean>(() => {
    return isGameStarted.value && props.gameState.phase == CatanGamePhase.PLAYER_TURN && isLocalPlayerTurn.value;
});

function canBuyItem(item: CatanBuyItem): boolean {
    if (!canBuy.value || !props.playerPrivateState) {
        return false;
    }
    if (!availableBuyItems.value) {
        return false;
    }
    const availableItemCount = availableBuyItems.value[item.type];
    return (availableItemCount == undefined || availableItemCount > 0) && canPayItem(item);
}

function buyItemClick(item: CatanBuyItem) {
    if (!canBuyItem(item)) {
        return;
    }
    if (item.type == CatanBuyItemType.DEVELOPMENT_CARD) {
        performAction<CatanBuyDevelopmentCardAction>({ type: 'CatanBuyDevelopmentCardAction' });
        return;
    }
    buildItemType.value = buildItemType.value === item.type ? undefined : item.type;
}

const buildHeaderHint = computed(() => {
    if (!isLocalPlayerTurn.value || needToDiscardCards.value) {
        return t('noActions');
    }
    const building = buildItemType.value ?? freeBuilding.value;
    return building ? t('buyItems.' + building) : t('chooseAction');
});

const buildTip = computed(() => {
    if (!isLocalPlayerTurn.value || needToDiscardCards.value) {
        return '';
    }
    if (buildItemType.value) {
        return t('buildTipChoose', { item: t('buyItems.' + buildItemType.value) });
    }
    if (freeBuilding.value) {
        return t('buildTipFree', { item: t('buyItems.' + freeBuilding.value) });
    }
    const available = buyItems.value.filter(item => {
        if (!canPayItem(item)) {
            return false;
        }
        const count = availableBuyItems.value?.[item.type];
        return count == undefined || count > 0;
    }).length;
    return t('buildTipCount', { count: available });
});

watch([isLocalPlayerTurn, needToDiscardCards], ([isTurn, mustDiscard]) => {
    if (!isTurn || mustDiscard) {
        buildItemType.value = undefined;
    }
});

const showEmbarkButton = computed(() => {
    return isGameStarted.value && isEmbarkPhase.value;
});

const showActionsCard = computed(() => {
    // Keep the actions panel visible for every player in a running game; while another player
    // is taking their turn the controls stay in place but are disabled.
    return isGameStarted.value && Boolean(localPlayer.value);
});

const canEndTurn = computed<boolean>(() => {
    return isGameStarted.value && props.gameState.phase == CatanGamePhase.PLAYER_TURN && isLocalPlayerTurn.value;
});

function endTurn() {
    if (!canEndTurn.value) {
        return;
    }
    performAction<CatanEndTurnAction>({ type: 'CatanEndTurnAction' });
}

function rollDices() {
    if (!canRollDices.value) {
        return;
    }
    props.gameState.dices.redDice = CatanDiceValue.NONE;
    props.gameState.dices.yellowDice = CatanDiceValue.NONE;
    performAction<CatanRollDicesAction>({ type: 'CatanRollDicesAction' });
}

const canEmbark = computed(() => {
    return isGameStarted.value && isLocalPlayerTurn.value && isEmbarkPhase.value &&
        Boolean(embarkData.value.road && embarkData.value.settlement);
});

function embark() {
    if (!canEmbark.value) {
        return;
    }
    performAction<CatanEmbarkAction>({
        type: 'CatanEmbarkAction',
        settlement: embarkData.value.settlement?.position!,
        road: embarkData.value.road?.position!
    });
    embarkData.value.settlement = undefined;
    embarkData.value.road = undefined;
}

function hasSettlemetOrCity(intersection: CatanIntersection, playerId: string) {
    return intersection.intersectionObjects.some(obj =>
        (obj.type == CatanIntersectionObjectType.SETTLEMENT ||
            obj.type == CatanIntersectionObjectType.CITY) &&
        obj.playerId == playerId
    );
}

function canBuildRoad(position: Vector2DLike): boolean {
    const me = localPlayer.value;
    if (!me) {
        return false;
    }
    const intersections = findByCoords(getEdgeVerticesPositions(position), intersectsByCoords.value)
        .filter(intersection => hasSettlemetOrCity(intersection, me.userId));
    const roads = findByCoords(getEdgeNeighborhoodsPositions(position), roadsByCoords.value)
        .filter(road => road.playerId == me.userId);
    return intersections.length != 0 || roads.length != 0;
}

function canEmbarkRoad(position: Vector2DLike): boolean {
    if (!embarkData.value.settlement) {
        return false;
    }
    return getEdgeVerticesPositions(position).some(vertex => Vector2D.equals(vertex, embarkData.value.settlement?.position));
}

function roadOverlayClick(position: Vector2D) {
    const me = localPlayer.value;
    if (isLocalPlayerTurn.value && me) {
        if (isEmbarkPhase.value) {
            let road = roadsByCoords.value.get(position);
            if (road) {
                if (road != embarkData.value.road) {
                    return;
                }
                removeElement(props.gameState.field.roads, road);
                embarkData.value.road = undefined;
                return;
            }

            if (embarkData.value.road) {
                return;
            }

            if (!canEmbarkRoad(position)) {
                return;
            }

            road = {
                playerId: me.userId,
                position: position
            };

            props.gameState.field.roads.push(road);
            embarkData.value.road = road;
        } else if (props.gameState.phase == CatanGamePhase.PLAYER_TURN) {
            if (buildItemType.value == CatanBuyItemType.ROAD || freeBuilding.value) {
                const road = roadsByCoords.value.get(position);
                if (road) {
                    return;
                }
                if (!canBuildRoad(position)) {
                    return;
                }
                performAction<CatanBuildRoadAction>({
                    type: 'CatanBuildRoadAction',
                    position: position
                });
                buildItemType.value = undefined;
            }
        }
    }
}

function intersectionOverlayClick(position: Vector2D) {
    const me = localPlayer.value;
    if (isLocalPlayerTurn.value && me) {
        if (isEmbarkPhase.value) {
            if (intersectionNeighbourhoodsOcupated(position)) {
                return;
            }

            let intersection: CatanIntersection | undefined = intersectsByCoords.value.get(position);
            if (intersection) {
                if (intersection != embarkData.value.settlement) {
                    return;
                }
                if (embarkData.value.road) {
                    if (getVertexEdgesPositions(position).some(pos => Vector2D.equals(pos, embarkData.value.road?.position))) {
                        removeElement(props.gameState.field.roads, embarkData.value.road);
                        embarkData.value.road = undefined;
                    }
                }
                removeElement(props.gameState.field.intersections, intersection);
                embarkData.value.settlement = undefined;
                return;
            }

            if (embarkData.value.settlement) {
                return;
            }

            const settlement = {
                playerId: me.userId,
                type: CatanIntersectionObjectType.SETTLEMENT
            };
            intersection = {
                position: position,
                intersectionObjects: [settlement]
            };

            props.gameState.field.intersections.push(intersection);
            embarkData.value.settlement = intersection;
        } else if (props.gameState.phase == CatanGamePhase.PLAYER_TURN) {
            if (buildItemType.value) {
                const intObjectType = buyItemToIntersectionObject(buildItemType.value);
                if (!intObjectType) {
                    return;
                }

                if (!canBuildIntObject(intObjectType, position, me.userId)) {
                    return;
                }

                performAction<CatanBuildIntObjectAction>({
                    type: 'CatanBuildIntObjectAction',
                    position: position,
                    objectType: intObjectType
                });
                buildItemType.value = undefined;
            }
        }
    }
}

function canBuildIntObject(intObjectType: CatanIntersectionObjectType, position: Vector2DLike, playerId: string): boolean {
    if (intObjectType == CatanIntersectionObjectType.CITY) {
        const intersection = intersectsByCoords.value.get(position);
        if (!intersection) {
            return false;
        }
        return intersection.intersectionObjects.some(obj =>
            obj.type == CatanIntersectionObjectType.SETTLEMENT && obj.playerId == playerId
        );
    }

    const neighborhoodInts = findByCoords(getVertexNeighborhoodsPositions(position), intersectsByCoords.value);
    const setType = [CatanIntersectionObjectType.CITY, CatanIntersectionObjectType.SETTLEMENT];
    if (intObjectType == CatanIntersectionObjectType.SETTLEMENT) {
        if (neighborhoodInts.some(neighborhood => neighborhood.intersectionObjects.some(obj => setType.includes(obj.type)))) {
            return false;
        }
        const intersection = intersectsByCoords.value.get(position);
        if (intersection && intersection.intersectionObjects.some(obj => setType.includes(obj.type))) {
            return false;
        }
        const roads = findByCoords(getVertexEdgesPositions(position), roadsByCoords.value);
        if (!roads.some(road => road.playerId == playerId)) {
            return false;
        }
    }
    return true;
}

const intersectsByCoords = computed(() => {
    return toCoordsArray(props.gameState.field.intersections);
});

const roadsByCoords = computed(() => {
    return toCoordsArray(props.gameState.field.roads);
});

function performAction<T extends GameAction>(action: T) {
    emit('performAction', action);
}
</script>
