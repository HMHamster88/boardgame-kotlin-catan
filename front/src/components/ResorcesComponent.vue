<template>
    <div class="cg-modal-stock">
        <div v-if="label" class="modal-stock-label">
            {{ label }}
            <small v-if="sublabel">{{ sublabel }}</small>
        </div>
        <span class="modal-stock-total">Σ <b>{{ total }}</b></span>
        <div class="modal-stock-items">
            <span v-for="resource in resourceTypes" :key="resource" class="stock-item" :title="resourceName(resource)">
                <img :src="resourcesImages[resource]" :alt="resourceName(resource)">
                <span>{{ resources[resource] ?? 0 }}</span>
            </span>
        </div>
    </div>
</template>

<script setup lang="ts">
import { computed, type PropType } from 'vue';
import { CatanResourceType, getAllResourcesCount, type CatanResources } from '../domain';
import { useI18n } from 'vue-i18n';
import { resourcesImages } from './graphics';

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

const props = defineProps({
    resources: {
        type: Object as PropType<CatanResources>,
        required: true
    },
    label: {
        type: String,
        default: ''
    },
    sublabel: {
        type: String,
        default: ''
    }
});

const resourceTypes = Object.values(CatanResourceType);
const total = computed(() => getAllResourcesCount(props.resources));
const resourceName = (type: CatanResourceType) => t(`resources.${type}`);
</script>
