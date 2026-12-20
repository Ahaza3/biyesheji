<template>
  <div class="photo" :aria-busy="!loaded&&!failed&&!!url">
    <span v-if="!url||failed">{{failed?'图片加载失败':'暂无图片'}}</span>
    <div v-else :class="demo?'sheet':'single'"><img :src="url" :style="style" alt="" @load="loaded=true" @error="failed=true"></div>
  </div>
</template>
<script>
export default {
  props:['item','orderId','inspectionId'],
  data:()=>({failed:false,loaded:false}),
  computed:{
    demo(){return /^demo-\d+$/.test(this.item.coverKey)},
    url(){return this.demo?'/items.png':this.item.coverKey?'/api/files/'+this.item.coverKey+(this.orderId?'?orderId='+this.orderId:this.inspectionId?'?inspectionId='+this.inspectionId:''):''},
    style(){
      const n=Number(this.item.coverKey?.slice(5))
      return !this.demo?{}:{width:'404%',height:'303%',maxWidth:'none',left:-(n%4)*101-.5+'%',top:-Math.floor(n/4)*101-.5+'%'}
    }
  },
  watch:{url(){this.failed=this.loaded=false}}
}
</script>

