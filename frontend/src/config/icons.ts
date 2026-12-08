import type { Component } from 'vue'
import {
  ArrowDown, Back, Bell, Box, Calendar, Camera, CaretBottom, CaretTop, ChatDotRound, Check, Checked,
  CircleCheck, CircleCheckFilled, CircleCloseFilled, Clock, Close, Collection, Connection, CopyDocument,
  Cpu, DataAnalysis, DataBoard, DataLine, Document, DocumentChecked, Download, EditPen, Expand, Files,
  Fold, FullScreen, Grid, HomeFilled, InfoFilled, Key, Lightning, Loading, Lock, MagicStick, Medal,
  Menu, Money, Monitor, MoreFilled, Odometer, PieChart, Plus, Position, Promotion, QuestionFilled,
  Reading, Refresh, Right, Search, Ship, Stamp, TrendCharts, Upload, UploadFilled, User, UserFilled,
  Van, Wallet, Warning, WindPower
} from '@element-plus/icons-vue'

// 菜单/看板/字典以字符串引用图标，必须在此注册，否则会被渲染成原生标签（如 <camera>）
export const APP_ICONS: Record<string, Component> = {
  ArrowDown, Back, Bell, Box, Calendar, Camera, CaretBottom, CaretTop, ChatDotRound, Check, Checked,
  CircleCheck, CircleCheckFilled, CircleCloseFilled, Clock, Close, Collection, Connection, CopyDocument,
  Cpu, DataAnalysis, DataBoard, DataLine, Document, DocumentChecked, Download, EditPen, Expand, Files,
  Fold, FullScreen, Grid, HomeFilled, InfoFilled, Key, Lightning, Loading, Lock, MagicStick, Medal,
  Menu, Money, Monitor, MoreFilled, Odometer, PieChart, Plus, Position, Promotion, QuestionFilled,
  Reading, Refresh, Right, Search, Ship, Stamp, TrendCharts, Upload, UploadFilled, User, UserFilled,
  Van, Wallet, Warning, WindPower
}
