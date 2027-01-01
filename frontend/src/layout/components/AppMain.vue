<template>
  <section class="app-main">
    <transition name="fade-transform" mode="out-in">
      <router-view :key="key" />
    </transition>
  </section>
</template>

<script>
export default {
  name: 'AppMain',
  computed: {
    key() {
      return this.$route.path
    }
  }
}
</script>

<style scoped lang="scss">
@import '~@/styles/variables';

.app-main {
  min-height: calc(100vh - #{$header-height});
  width: 100%;
  padding: 28px;
  @media (max-width: 700px) { padding: 16px; }
}
.fixed-header + .app-main { padding-top: $header-height + 28px; }
</style>
