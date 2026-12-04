<template>
  <el-config-provider :locale="epLocale">
    <router-view />
    <AiAssistant />
  </el-config-provider>
</template>

<script setup lang="ts">
import { epLocale } from '@/utils/i18n'
import AiAssistant from '@/components/AiAssistant.vue'
</script>
