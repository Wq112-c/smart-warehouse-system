<template>
  <main class="auth-page">
    <aside class="auth-scene">
      <div class="auth-brand">
        <img src="/mark.svg" alt="" width="38" height="38">
        云栈仓储
      </div>
      <div class="scene-content">
        <img class="warehouse" src="/warehouse.svg" alt="">
        <h2>智能仓储管理系统</h2>
        <ul>
          <li>物料管理</li>
          <li>采购协同</li>
          <li>库存跟踪</li>
        </ul>
      </div>
    </aside>
    <section class="auth-main">
      <div class="auth-card">
        <header class="auth-header">
          <h1>{{ title }}</h1>
          <p>{{ description }}</p>
        </header>
        <slot />
      </div>
    </section>
  </main>
</template>

<script>
export default {
  name: 'AuthLayout',
  props: {
    title: { type: String, required: true },
    description: { type: String, required: true }
  }
}
</script>
