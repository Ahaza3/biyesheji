<template>
  <div class="photo" :aria-busy="!loaded&&!failed&&!!url">
    <span v-if="!url||failed">{{failed?'图片加载失败':'暂无图片'}}</span>
    <div v-else :class="{sheet:!item.mine}"><img :src="url" :style="style" alt="" @load="loaded=true" @error="failed=true"></div>
  </div>
</template>
<script>
export default {
  props:['item'],
  data:()=>({failed:false,loaded:false}),
  computed:{
    url(){return this.item.mine?this.item.image:'/items.png'},
    style(){
      const n=this.item.id
      return this.item.mine?{}:{width:'404%',height:'303%',maxWidth:'none',left:-(n%4)*101-.5+'%',top:-Math.floor(n/4)*101-.5+'%'}
    }
  },
  watch:{url(){this.failed=this.loaded=false}}
}
</script>

