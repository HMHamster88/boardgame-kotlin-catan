import type { GameFrontService } from "boardgame-web-common/front";
import type { Component } from "vue";

import CatanSettings from "./components/CatanSettings.vue";
import CatanGameView from "./components/CatanGameView.vue";
import GameIcon from "./components/GameIcon.vue";
import PlayerComponent from "./components/PlayerComponent.vue";
import StatisticsComponent from "./components/StatisticsComponent.vue";

export const catanGameType = "CATAN"

export class CatanFrontService implements GameFrontService {
    canAddBot: boolean = false
    type: string = catanGameType
    gameIconComponent: Component = GameIcon
    settingsComponent: Component = CatanSettings
    gameViewComponent: Component = CatanGameView
    playerComponent: Component = PlayerComponent
    statisticsComponent: Component | undefined = StatisticsComponent
    playerSettingsComponent: Component | undefined = undefined
    createOrMigratePlayerGameSettings = undefined
    createOrMigratePlayerGameInstanceSettings = undefined
    localization: any = {
        en: {
            CATAN: 'Catan',
            playerAcceptedDeal: "{player} accepted the deal",
            playersRejectedDeal: "All players rejected the deal",
            youRobbed: 'You robbed {resource} from player {playerName}',
            playerStoleFromYou: 'Player {playerName} stole {resource} from you',
            resourceType: {
                WOOD: "wood",
                WOOL: "sheep",
                GRAIN: "wheat",
                CLAY: "brick",
                ORE: "ore"
            }
        },
        ru: {
            CATAN: 'Колонизаторы',
            playerAcceptedDeal: "{player} принял сделку",
            playersRejectedDeal: "Все игроки отклонили сделку",
            youRobbed: 'Вы забрали ресурс «{resource}» у игрока {playerName}',
            playerStoleFromYou: 'Игрок {playerName} забрал у вас ресурс «{resource}»',
            resourceType: {
                WOOD: "Дерево",
                WOOL: "Овца",
                GRAIN: "Пшеница",
                CLAY: "Кирпич",
                ORE: "Руда"
            }
        }
    }
    gameStaticSettings = {
        minPlayers: 2,
        maxPlayers: 6
    }

}