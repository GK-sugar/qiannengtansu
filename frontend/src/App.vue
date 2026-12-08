<template>
  <el-config-provider :locale="epLocale">
    <router-view />
    <AiAssistant v-if="!isFullscreen" />
  </el-config-provider>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { epLocale } from '@/utils/i18n'
import AiAssistant from '@/components/AiAssistant.vue'

const route = useRoute()
const isFullscreen = computed(() => Boolean(route.meta.fullscreen))
</script>
