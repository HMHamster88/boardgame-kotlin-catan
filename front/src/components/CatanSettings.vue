<template>
    <div class="catan-settings">
        <div class="settings-layout">
            <div class="settings-controls">
                <div>
                    <label class="cg-field-label" for="catan-field-type">{{ t('fieldType') }}</label>
                    <div class="select-wrap">
                        <select id="catan-field-type" class="cg-select" :value="settings.fieldGenerationSettings.fieldType"
                            :disabled="!canEdit" @change="onFieldTypeChange">
                            <option v-for="type in fieldTypes" :key="type.value" :value="type.value">{{ type.label }}</option>
                        </select>
                        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"
                            stroke-linejoin="round" aria-hidden="true">
                            <path d="m6 9 6 6 6-6" />
                        </svg>
                    </div>
                </div>

                <div class="cg-toggle-row">
                    <div>
                        <b>{{ t('spreadCircularNumbers') }}</b>
                        <small>{{ t('spreadCircularNumbersHint') }}</small>
                    </div>
                    <button type="button" class="cg-switch" :class="{ on: settings.fieldGenerationSettings.spreadCircularNumbers }"
                        :disabled="!canEdit" :aria-pressed="settings.fieldGenerationSettings.spreadCircularNumbers"
                        :aria-label="t('spreadCircularNumbers')"
                        @click="settings.fieldGenerationSettings.spreadCircularNumbers = !settings.fieldGenerationSettings.spreadCircularNumbers">
                        <span></span>
                    </button>
                </div>

                <div class="cg-toggle-row">
                    <div>
                        <b>{{ t('spreadHexTypes') }}</b>
                        <small>{{ t('spreadHexTypesHint') }}</small>
                    </div>
                    <button type="button" class="cg-switch" :class="{ on: settings.fieldGenerationSettings.spreadHexTypes }"
                        :disabled="!canEdit" :aria-pressed="settings.fieldGenerationSettings.spreadHexTypes"
                        :aria-label="t('spreadHexTypes')"
                        @click="settings.fieldGenerationSettings.spreadHexTypes = !settings.fieldGenerationSettings.spreadHexTypes">
                        <span></span>
                    </button>
                </div>

                <div class="cg-number-row">
                    <div class="cg-number-field">
                        <label for="catan-max-points">{{ t('maxPoints') }}</label>
                        <input id="catan-max-points" class="cg-input" type="number" min="4" :disabled="!canEdit"
                            :value="settings.maxPoints" @input="onNumberInput('maxPoints', $event)">
                    </div>
                    <div class="cg-number-field">
                        <label for="catan-max-resources">{{ t('maxResorceCount') }}</label>
                        <input id="catan-max-resources" class="cg-input" type="number" min="4" :disabled="!canEdit"
                            :value="settings.maxResourceCount" @input="onNumberInput('maxResourceCount', $event)">
                    </div>
                </div>

                <div class="cg-toggle-row">
                    <div>
                        <b>{{ t('resourcesForEachEvenSettlement') }}</b>
                        <small>{{ t('resourcesForEachEvenSettlementHint') }}</small>
                    </div>
                    <button type="button" class="cg-switch" :class="{ on: settings.resourcesForEachEvenSettlement }"
                        :disabled="!canEdit" :aria-pressed="settings.resourcesForEachEvenSettlement"
                        :aria-label="t('resourcesForEachEvenSettlement')"
                        @click="settings.resourcesForEachEvenSettlement = !settings.resourcesForEachEvenSettlement">
                        <span></span>
                    </button>
                </div>

                <div class="cg-toggle-row">
                    <div>
                        <b>{{ t('resourceForRobberOnVacantHex') }}</b>
                        <small>{{ t('resourceForRobberOnVacantHexHint') }}</small>
                    </div>
                    <button type="button" class="cg-switch" :class="{ on: settings.resourceForRobberOnVacantHex }"
                        :disabled="!canEdit" :aria-pressed="settings.resourceForRobberOnVacantHex"
                        :aria-label="t('resourceForRobberOnVacantHex')"
                        @click="settings.resourceForRobberOnVacantHex = !settings.resourceForRobberOnVacantHex">
                        <span></span>
                    </button>
                </div>

                <button type="button" class="generate-btn" :disabled="!canEdit" @click="generateGameField">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"
                        stroke-linejoin="round" aria-hidden="true">
                        <path d="M20 12a8 8 0 0 1-14.9 4M4 12a8 8 0 0 1 14.9-4" />
                        <path d="M4 16v-4h4M20 8v4h-4" />
                    </svg>
                    {{ t('generateField') }}
                </button>
            </div>

            <div class="settings-map-block">
                <div class="settings-map-head">
                    <b>{{ t('mapTitle') }}</b>
                    <span class="map-badge">{{ mapBadge }}</span>
                </div>
                <div class="settings-map-surface">
                    <CatanBoardView v-if="settings.field" :field="settings.field" :players="[]" :interactive="false" />
                </div>
            </div>
        </div>
    </div>
</template>

<script setup lang="ts">
import '../styles/catan.css';
import { computed, type PropType } from 'vue';
import { useI18n } from 'vue-i18n';
import type { GameAction } from 'boardgame-web-common';
import {
    CatanGameFieldType,
    type CatanGameSettings,
    type CatanGenerateFieldAction
} from '../domain';
import CatanBoardView from './CatanBoardView.vue';

const { t } = useI18n({
    locale: 'en',
    messages: {
        en: {
            fieldTypes: {
                CLASSIC: 'Classic',
                EXTENDED: 'Extended'
            },
            fieldType: 'Field type',
            spreadCircularNumbers: 'Spread numbers',
            spreadCircularNumbersHint: 'Randomly arrange numbers on hexes',
            spreadHexTypes: 'Spread hex types',
            spreadHexTypesHint: 'Random order of terrain types',
            maxPoints: 'Victory points',
            maxResorceCount: 'Max resources',
            resourcesForEachEvenSettlement: 'Resources for every second settlement',
            resourcesForEachEvenSettlementHint: 'Extra starting resources',
            resourceForRobberOnVacantHex: 'Resource for the robber on an empty hex',
            resourceForRobberOnVacantHexHint: 'When there are no buildings nearby',
            generateField: 'Generate field',
            mapTitle: 'Field map',
            hexes: 'hexes'
        },
        ru: {
            fieldTypes: {
                CLASSIC: 'Классика',
                EXTENDED: 'Расширенный'
            },
            fieldType: 'Тип поля',
            spreadCircularNumbers: 'Распределить номера',
            spreadCircularNumbersHint: 'Случайно расставить числа на гексах',
            spreadHexTypes: 'Распределить типы гексов',
            spreadHexTypesHint: 'Случайный порядок ресурсов',
            maxPoints: 'Победные очки',
            maxResorceCount: 'Максимум ресурсов',
            resourcesForEachEvenSettlement: 'Ресурсы за каждое второе поселение',
            resourcesForEachEvenSettlementHint: 'Дополнительный старт',
            resourceForRobberOnVacantHex: 'Ресурс за разбойника на пустом гексе',
            resourceForRobberOnVacantHexHint: 'Если рядом нет построек',
            generateField: 'Сгенерировать поле',
            mapTitle: 'Карта поля',
            hexes: 'гексов'
        }
    }
});

const props = defineProps({
    settings: {
        type: Object as PropType<CatanGameSettings>,
        required: true
    },
    canEdit: {
        type: Boolean,
        default: true
    }
});

const emit = defineEmits<{
    (e: 'performAction', action: GameAction): void
}>();

const fieldTypes = Object.values(CatanGameFieldType).map(value => ({
    value,
    label: t(`fieldTypes.${value}`)
}));

const fieldTypeLabel = computed(() => {
    const type = props.settings.fieldGenerationSettings.fieldType;
    return t(`fieldTypes.${type}`);
});

const mapBadge = computed(() => {
    const count = props.settings.field?.hexes?.length ?? 0;
    return `${fieldTypeLabel.value} · ${count} ${t('hexes')}`;
});

function onFieldTypeChange(event: Event) {
    if (!props.canEdit) {
        return;
    }
    const value = (event.target as HTMLSelectElement).value as CatanGameFieldType;
    props.settings.fieldGenerationSettings.fieldType = value;
}

function onNumberInput(key: 'maxPoints' | 'maxResourceCount', event: Event) {
    if (!props.canEdit) {
        return;
    }
    const value = Number((event.target as HTMLInputElement).value);
    if (Number.isFinite(value) && value >= 4) {
        props.settings[key] = Math.floor(value);
    }
}

function generateGameField() {
    if (!props.canEdit) {
        return;
    }
    const action: CatanGenerateFieldAction = { type: 'CatanGenerateFieldAction' };
    emit('performAction', action);
}
</script>
