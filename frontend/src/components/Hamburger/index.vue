<template>
  <button class="toggle" :aria-label="isActive ? '收起导航' : '展开导航'" :aria-expanded="String(isActive)" @click="toggleClick">
    <svg :class="{'is-active': isActive}" class="hamburger" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
      <path d="M3 5h18M3 19h18M12 10h9m-9 4h9M4 9l3 3-3 3" />
    </svg>
  </button>
</template>

<script>
export default {
  name: 'Hamburger',
  props: { isActive: Boolean },
  methods: {
    toggleClick() {
      this.$emit('toggleClick')
    }
  }
}
</script>

<style scoped>
.toggle { display: grid; place-items: center; width: 38px; height: 38px; color: #48636c; border: none; background: none; cursor: pointer; border-radius: 8px; }
.toggle:hover { color: #087f70; background: #edf8f5; }
.hamburger { width: 21px; }
.hamburger.is-active { transform: scaleX(-1); }
</style>
