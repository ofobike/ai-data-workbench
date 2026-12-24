import { createRouter, createWebHistory } from 'vue-router'
import OverviewView from '@/views/OverviewView.vue'
import TasksView from '@/views/TasksView.vue'
import TaskDetailView from '@/views/TaskDetailView.vue'
import InspectionsView from '@/views/InspectionsView.vue'

// taskKey 包含 "|" 字符，详情页统一改用 query 参数承载，避免路径段编码/截断问题；
// 任务列表页会从 route.query 初始化筛选条件，方便从巡检等页面带参跳转。
const routes = [
  { path: '/', name: 'overview', component: OverviewView },
  { path: '/tasks', name: 'tasks', component: TasksView },
  { path: '/task', name: 'task-detail', component: TaskDetailView },
  { path: '/inspections', name: 'inspections', component: InspectionsView },
  { path: '/:pathMatch(.*)*', redirect: '/' },
]

export default createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 }),
})
