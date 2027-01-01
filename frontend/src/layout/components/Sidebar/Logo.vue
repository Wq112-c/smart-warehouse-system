<template>
  <router-link class="sidebar-brand" :to="$store.getters.management ? '/dashboard' : '/client/home'" aria-label="云栈仓储首页">
    <img src="/mark.svg" width="33" height="33" alt="">
    <span v-if="!collapse">云栈仓储</span>
  </router-link>
</template>

<script>
export default {
  name: 'SidebarLogo',
  props: {
    collapse: Boolean
  }
}
</script>
