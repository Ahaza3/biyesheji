<template>
<div class="preview board">
  <div class="page">
    <header>
      <div class="logo"><svg viewBox="0 0 40 40" aria-hidden="true"><path d="M6 12h28l3 24H3Z" fill="currentColor"/><path d="M12 14Q12-6 24 4Q28 7 28 14" stroke="currentColor" fill="none" stroke-width="3"/><path d="M12 21q8 14 16 0" fill="none" stroke="var(--paper)" stroke-width="3"/></svg>拾集</div>
      <span>校园二手布告栏</span>
      <div class="right"><i class="el-icon-location-outline"></i> 校内面交</div>
    </header>
    <section class="intro">
      <svg class="plane" viewBox="0 0 170 85" fill="none" stroke="currentColor" stroke-width="2.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <path d="M4 75Q62 79 61 49Q58 32 43 48Q32 72 96 48" stroke-dasharray="6 7"/>
        <path d="M80 26L160 6L125 65L112 40L100 54L101 36Z" fill="#fffdf6"/><path d="M101 36L160 6L112 40L100 54Z" fill="#9fc4ff"/>
      </svg>
      <h1>同学，来逛摊！</h1>
      <svg class="smile" viewBox="0 0 110 95" aria-hidden="true">
        <g stroke="currentColor" stroke-width="3" stroke-linecap="round"><circle cx="51" cy="50" r="36" fill="#ffdb50"/><path d="M39 38v8m23-8v8M31 55q21 34 40 0M88 20l9-9M94 30l12-3M78 13l2-10" fill="none"/></g>
      </svg>
    </section>
    <main>
        <div class="filters" aria-label="按场景浏览">
          <button v-for="(label,i) in labels" :key="label" :aria-pressed="group===i" @click="group=i">{{label}}</button>
        </div>
        <div class="goods">
          <button class="listing" v-for="item in items" :key="item.id" @click="show(item)">
            <photo :item="item"/>
            <div class="caption">
              <h3>{{item.title}}</h3>
              <div class="location"><i class="el-icon-location-outline"></i> {{item.place}}</div>
            </div>
            <strong>¥{{item.price}}</strong>
          </button>
        </div>
    </main>
  </div>
  <dialog ref="detail" aria-label="商品预览" @click.self="$refs.detail.close()">
    <div v-if="selected">
      <photo :item="selected"/>
      <button class="close" aria-label="关闭详情" @click="$refs.detail.close()">×</button>
      <section><h2>{{selected.title}}</h2><p>{{selected.desc}}</p><strong>¥{{selected.price}}</strong>　{{selected.quality}}　·　{{selected.place}}</section>
    </div>
  </dialog>
</div>
</template>

<script>
import Photo from './components/Photo.vue'
import { goods } from './market'
import 'element-ui/lib/theme-chalk/icon.css'
import './style.css'

const groups = [
  [0, 1, 2, 5, 3, 7, 4, 6, 11, 9, 10, 8],
  [1, 8, 9, 4],
  [5, 10, 0, 4],
  [2, 6, 7, 3],
  [11, 3, 9, 0],
]

export default {
  components: { Photo },
  data: () => ({
    labels: ['全部摊位', '自习室', '宿舍里', '去户外', '兴趣角'],
    group: 0,
    selected: null,
  }),
  computed: {
    items() {
      return groups[this.group].map(id => goods[id])
    },
  },
  methods: {
    show(item) {
      this.selected = item
      this.$nextTick(() => this.$refs.detail.showModal())
    },
  },
}
</script>
