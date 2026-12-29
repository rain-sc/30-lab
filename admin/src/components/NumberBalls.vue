<script setup lang="ts">
// 一排號碼球：由小到大顯示；hits 裡的號碼標成「中了」，special 顯示在 + 後面
import { computed } from "vue";

const props = defineProps<{
  numbers: number[];
  special?: number | null;
  /** 開獎號碼（要標出中了哪幾個時才給） */
  hits?: number[] | null;
  /** 這排是不是含特別號碼（注單的一注：中了特別號碼時標出來） */
  specialHits?: number | null;
}>();

const sorted = computed(() => [...props.numbers].sort((a, b) => a - b));
const hitSet = computed(() => new Set(props.hits ?? []));
</script>

<template>
  <span class="balls">
    <span
      v-for="n in sorted"
      :key="n"
      class="ball"
      :class="{ 'ball-hit': hitSet.has(n), 'ball-special-hit': specialHits != null && n === specialHits }"
    >{{ n }}</span>
    <template v-if="special != null">
      <span class="ball-plus">+</span>
      <span class="ball ball-special">{{ special }}</span>
    </template>
  </span>
</template>

<style scoped>
.balls {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
}
.ball {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border-radius: 50%;
  border: 1px solid var(--el-border-color);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}
.ball-hit {
  background: var(--el-color-primary);
  border-color: var(--el-color-primary);
  color: #fff;
  font-weight: 600;
}
.ball-special,
.ball-special-hit {
  border-color: var(--el-color-warning);
  font-weight: 600;
}
.ball-special-hit {
  background: var(--el-color-warning-light-7);
}
.ball-plus {
  color: var(--el-text-color-secondary);
}
</style>
