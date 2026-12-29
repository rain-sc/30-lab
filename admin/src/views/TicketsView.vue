<script setup lang="ts">
// 注單查詢（OPERATOR 以上）：網址可以帶 ?drawNo=，從期數監控跳過來時用
import { computed } from "vue";
import { useRoute } from "vue-router";
import TicketList from "@/components/TicketList.vue";

const route = useRoute();
const initialDrawNo = computed(() => (typeof route.query.drawNo === "string" ? route.query.drawNo : undefined));
</script>

<template>
  <el-card shadow="never">
    <TicketList :key="initialDrawNo ?? ''" :initial-draw-no="initialDrawNo" />
  </el-card>
</template>
