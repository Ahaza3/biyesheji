import {api,upload} from '../api/client'

export const labels={
  PRODUCT:'违规商品',FALSE:'虚假描述',MALICIOUS:'恶意差评',ABUSE:'辱骂或人身攻击',THREAT:'威胁',HARASS:'恶意骚扰',
  PENDING:'待处理',RESOLVED:'已处理',KEEP:'保留原状',INVALIDATE:'评价作废',HIDE:'隐藏文字',VIOLATION:'认定违规',TAKEDOWN:'违规下架',
  TEMP:'限时限制',WARNING:'警告',PERMANENT:'永久限制',UPHOLD:'维持',REVOKE:'撤销',REDUCE:'减轻',
  APPROVE:'通过',REJECT:'退回修改',BLOCKED:'违规下架',CANCEL:'裁定取消',COMPLETE:'裁定成交',
  COMPLETED:'已成交',CANCELLED:'已取消',DISPUTED:'争议中',WAITING:'待交接',ONE_CONFIRMED:'单方确认',
  MANUAL:'主动申请',TIMEOUT:'回应超时',TRADE:'交易',INTERACTION:'互动',AUDIT:'审核',SYSTEM:'系统'
}

export const time=t=>t?.slice(0,16).replace('T',' ')
export const keys=value=>typeof value==='string'?JSON.parse(value):value||[]

export const actions={
  data:()=>({labels,busy:false,error:'',success:''}),
  methods:{
    time,keys,
    async run(fn){
      if(this.busy)return
      this.busy=true;this.error='';this.success=''
      try{await fn()}catch(e){this.error=e.message}finally{this.busy=false}
    },
    async files(purpose){
      const keys=[]
      for(const file of this.$refs.files?.files||[])keys.push(await upload(file,purpose))
      return keys
    },
    async pages(path){
      const all=[]
      for(let page=1;;page++){
        const rows=await api(path+'?page='+page)
        all.push(...rows)
        if(rows.length<20)return all
      }
    }
  }
}
