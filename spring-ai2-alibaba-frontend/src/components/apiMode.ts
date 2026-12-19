export interface ApiMode {
  key: string
  label: string
  desc: string
  /** 中文短名称；提供后在按钮内显示为两行（中文名 + 接口路径） */
  name?: string
}
