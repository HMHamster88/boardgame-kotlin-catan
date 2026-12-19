<template>
    <div class="cg-dev-icon" aria-hidden="true">
        <svg v-if="type === CatanDevelopmentCardType.KNIGNT" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="M12 2.6 19 5.4v5.8c0 5-3 8.7-7 10.2-4-1.5-7-5.2-7-10.2V5.4L12 2.6Z" />
            <path d="m12 7 1.3 2.7 3 .4-2.2 2.1.5 3-2.6-1.4-2.6 1.4.5-3-2.2-2.1 3-.4L12 7Z" fill="currentColor" stroke="none" />
        </svg>
        <svg v-else-if="type === CatanDevelopmentCardType.BUILD_ROADS" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
            <path d="M7 20 12 4l5 16" />
            <path d="M10 14h4" stroke-dasharray="2 2" />
        </svg>
        <svg v-else-if="type === CatanDevelopmentCardType.MONOPOLY" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="m3 8 4.5 4L12 5l4.5 7L21 8l-2 10H5L3 8Z" />
            <path d="M6 21h12" />
        </svg>
        <svg v-else-if="type === CatanDevelopmentCardType.YEAR_OF_PLENTY" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="M12 21c-4.4-2.8-6.6-6.2-6.6-10.2C5.4 7 8.4 4 12 4s6.6 3 6.6 6.8C18.6 14.8 16.4 18.2 12 21Z" />
            <path d="M12 4v17M8 8.5c1.4.6 2.6 1.8 4 3.5 1.4-1.7 2.6-2.9 4-3.5M7.5 14c1.5.4 3 1.4 4.5 3 1.5-1.6 3-2.6 4.5-3" />
        </svg>
        <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="M4 20V11l8-6 8 6v9H4Z" />
            <path d="M12 5v6M9 8h6M10 20v-5h4v5" />
        </svg>
    </div>
</template>

<script setup lang="ts">
import { CatanDevelopmentCardType } from '../domain';

defineProps({
    type: {
        type: String,
        required: true
    }
});
</script>

<style scoped>
.cg-dev-icon {
    display: contents;
}
</style>
