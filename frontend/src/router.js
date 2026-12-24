import { createRouter, createWebHistory } from 'vue-router'
import OverviewView from './views/OverviewView.vue'
import TasksView from './views/TasksView.vue'
import TaskDetailView from './views/TaskDetailView.vue'
import InspectionsView from './views/InspectionsView.vue'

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
