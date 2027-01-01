<template>
  <main class="missing">
    <img src="/warehouse.svg" alt="">
    <section>
      <strong>404</strong>
      <h1>找不到这个页面</h1>
      <p>请检查访问地址，或返回工作台继续操作。</p>
      <el-button type="primary" icon="el-icon-back" @click="$router.replace(home)">返回工作台</el-button>
    </section>
  </main>
</template>

<script>
import { homePath } from '@/utils/access'

export default {
  name: 'Page404',
  computed: {
    home() { return homePath(this.$store.getters.permissions) }
  }
}
</script>

<style scoped lang="scss">
@import '~@/styles/variables';

.missing {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-wrap: wrap;
  gap: 32px;
  padding: 32px;
  min-height: 100vh;
  img { width: min(100%, 420px); }
  strong { color: $brand; font-size: 42px; }
  h1 { font-size: 26px; }
  p { margin: 10px 0 24px; color: $muted; }
}
@media (max-width: 820px) {
  .missing { flex-direction: column; text-align: center; }
}
</style>
