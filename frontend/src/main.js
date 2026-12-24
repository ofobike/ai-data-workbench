import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import './assets/styles/main.css'

// 应用入口：只负责挂载 Vue、路由和全局样式，页面级逻辑放在 views / composables 中。

createApp(App).use(router).mount('#app')
