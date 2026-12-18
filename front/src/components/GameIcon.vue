<template>
    <span class="game-icon-badge" :style="badgeStyle" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
            <path d="M12 4.6 15.64 6.7v4.2L12 13 8.36 10.9V6.7L12 4.6Z" fill="currentColor" fill-opacity=".16" />
            <path d="M12 4.6 15.64 6.7v4.2L12 13 8.36 10.9V6.7L12 4.6Z" />
            <path d="M8.36 10.9 12 13v4.2l-3.64 2.1-3.63-2.1v-4.2l3.63-2.1Z" />
            <path d="M15.64 10.9 19.27 13v4.2L15.64 19.3l-3.64-2.1V13l3.64-2.1Z" />
        </svg>
    </span>
</template>

<script setup lang="ts">
import { computed } from 'vue';

const props = defineProps({
    size: {
        type: Number,
        default: 40
    }
});

const badgeStyle = computed(() => ({
    width: `${props.size}px`,
    height: `${props.size}px`,
    borderRadius: `${Math.max(8, Math.round(props.size * 0.31))}px`
}));
</script>

<style scoped>
.game-icon-badge {
    display: grid;
    place-items: center;
    flex: 0 0 auto;
    color: #fff;
    background: linear-gradient(145deg, #d59043, #b16c2b);
    box-shadow: inset 0 1px 0 rgba(255, 255, 255, .32), 0 4px 10px rgba(181, 108, 43, .26);
}

.game-icon-badge svg {
    width: 58%;
    height: 58%;
    display: block;
}
</style>
