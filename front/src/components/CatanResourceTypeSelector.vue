<template>
    <div class="res-select-row">
        <button v-for="resource in resourceTypes" :key="resource" type="button" class="res-select-btn"
            :class="{ selected: resource === model }" :aria-pressed="resource === model"
            :title="resourceName(resource)" :disabled="disabled" @click="selectResource(resource)">
            <img :src="resourcesImages[resource]" :alt="resourceName(resource)">
            <span>{{ resourceName(resource) }}</span>
        </button>
    </div>
</template>

<script setup lang="ts">
import { CatanResourceType } from '../domain';
import { resourcesImages } from './graphics';
import { useI18n } from 'vue-i18n';

const { t } = useI18n({
    locale: 'en',
    messages: {
        en: {
            resources: {
                WOOD: 'Wood',
                WOOL: 'Sheep',
                GRAIN: 'Wheat',
                CLAY: 'Brick',
                ORE: 'Ore'
            }
        },
        ru: {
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

withDefaults(defineProps<{ disabled?: boolean }>(), {
    disabled: false
});

const model = defineModel<CatanResourceType | undefined>();
const resourceTypes = Object.values(CatanResourceType);
const resourceName = (type: CatanResourceType) => t(`resources.${type}`);

function selectResource(type: CatanResourceType) {
    model.value = model.value === type ? undefined : type;
}
</script>
