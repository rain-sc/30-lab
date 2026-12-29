// ECharts 按需引入：只註冊用到的圖表和元件（整包引入約 1 MB）
import { BarChart, LineChart } from "echarts/charts";
import { GridComponent, LegendComponent, TooltipComponent } from "echarts/components";
import { use } from "echarts/core";
import { CanvasRenderer } from "echarts/renderers";

use([BarChart, LineChart, GridComponent, LegendComponent, TooltipComponent, CanvasRenderer]);

/**
 * 圖表配色（dataviz 預設色板的前兩個類別色，已驗證色盲可分；後台目前只有淺色模式）。
 * 顏色跟著「是什麼」走，不跟著順序走：投注額永遠是藍、派彩永遠是橘。
 */
export const CHART_COLORS = {
  bet: "#257de0",
  payout: "#f47230",
  /** 單一系列（下注人數）用第一個類別色 */
  single: "#257de0",
  grid: "#ececec",
  axis: "#666666",
  text: "#191919",
} as const;
