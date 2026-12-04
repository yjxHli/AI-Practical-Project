<script setup lang="ts">
import { RouterView } from 'vue-router'
import sprite from './assets/prototype-sprite.svg?raw'
</script>

<template>
  <div class="app-icon-sprite" aria-hidden="true" v-html="sprite" />
  <RouterView />
</template>

<style>
.app-icon-sprite {
  position: absolute;
  width: 0;
  height: 0;
  overflow: hidden;
}
</style>
