<template>
    <svg v-if="type === CatanBuyItemType.ROAD" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
        <path d="M7 20 12 4l5 16" />
        <path d="M10 14h4" stroke-dasharray="2 2" />
    </svg>
    <svg v-else-if="type === CatanBuyItemType.SETTLEMENT" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round" aria-hidden="true">
        <path d="M4 20V11l8-6 8 6v9H4Z" />
        <path d="M10 20v-5h4v5" />
    </svg>
    <svg v-else-if="type === CatanBuyItemType.CITY" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round" aria-hidden="true">
        <path d="M3 20V10h5V6h4v4h4V8h5v12H3Z" />
        <path d="M8 20v-4h3v4M15 20v-4h3v4" />
    </svg>
    <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <rect x="6" y="3.5" width="12" height="17" rx="2.4" />
        <path d="M12 8.5v5M9.5 11h5" />
    </svg>
</template>

<script setup lang="ts">
import { CatanBuyItemType } from '../domain';

defineProps({
    type: {
        type: String,
        required: true
    },
    color: {
        type: String,
        default: ''
    }
});
</script>
