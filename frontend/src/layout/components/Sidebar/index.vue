<template>
  <nav aria-label="主导航">
    <logo v-if="$store.state.settings.sidebarLogo" :collapse="isCollapse" />
    <el-scrollbar wrap-class="scrollbar-wrapper">
      <el-menu :default-active="$route.meta.activeMenu || $route.path" :collapse="isCollapse" :collapse-transition="false">
        <template v-for="group in groups">
          <li :key="group.title" class="menu-section" role="presentation"><span v-if="!isCollapse">{{ group.title }}</span></li>
          <sidebar-item v-for="route in group.routes" :key="route.path" :item="route" :base-path="route.path" />
        </template>
      </el-menu>
    </el-scrollbar>
  </nav>
</template>

<script>
import { allowed } from '@/utils/access'
import Logo from './Logo'
import SidebarItem from './SidebarItem'

export default {
  components: { SidebarItem, Logo },
  computed: {
    isCollapse() {
      return !this.$store.getters.sidebar.opened && this.$store.getters.device !== 'mobile'
    },
    groups() {
      const workspace = { title: '工作空间', routes: [] }
      const tools = { title: '个人与工具', routes: [] }
      this.$router.options.routes.forEach(route => {
        if (route.hidden) return
        route.children.filter(child => allowed(child.meta, this.$store.getters.permissions))
          .forEach(child => {
            const group = child.meta.portal ? workspace : tools
            const path = (route.path === '/' ? '' : route.path) + '/' + child.path
            group.routes.push({ path, children: [{ ...child, path: '' }] })
          })
      })
      return [workspace, tools].filter(group => group.routes.length)
    }
  }
}
</script>
