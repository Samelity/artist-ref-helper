import { createRouter, createWebHashHistory } from 'vue-router'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/', redirect: '/text' },
    { path: '/text', name: 'text', component: () => import('@/views/TextSearchView.vue') },
    { path: '/image', name: 'image', component: () => import('@/views/ImageSearchView.vue') },
    { path: '/remote', name: 'remote', component: () => import('@/views/RemoteSearchView.vue') },
    { path: '/library', name: 'library', component: () => import('@/views/LibraryView.vue') },
    { path: '/upload', name: 'upload', component: () => import('@/views/UploadView.vue') },
    { path: '/duplicates', name: 'duplicates', component: () => import('@/views/DuplicatesView.vue') },
    {
      path: '/boards',
      name: 'boards',
      component: () => import('@/views/BoardsView.vue'),
      meta: { flushLayout: true },
    },
    {
      path: '/boards/:boardId',
      name: 'board-detail',
      component: () => import('@/views/BoardsView.vue'),
      meta: { flushLayout: true },
    },
    {
      path: '/reference',
      name: 'reference',
      component: () => import('@/views/ReferenceView.vue'),
      meta: { flushLayout: true },
    },
    {
      path: '/reference/:sessionId',
      name: 'reference-detail',
      component: () => import('@/views/ReferenceView.vue'),
      meta: { flushLayout: true },
    },
  ],
})

export default router
