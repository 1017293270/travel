// 「下一站」示例数据：一场真实的双人旅行
// 房间「十月往南走」：mopus（上海）与 manpt（杭州），10.2-10.8，人均预算 ¥4500

export type Vote = "want" | "maybe" | "no";

export interface Traveler {
  id: string;
  name: string;
  city: string;
  color: string; // 头像底色
  pace: string;
  interests: string[];
}

export interface Spot {
  id: string;
  name: string;
  type: "景点" | "美食" | "体验";
  hours: number; // 建议停留
  cost: number; // 人均
  note: string;
}

export interface City {
  id: string;
  provinceId: string;
  name: string;
  pinyin: string;
  tagline: string;
  bestSeason: string;
  days: string;
  budget: string; // 人均总预算
  pace: string[];
  coords: [number, number]; // [经度, 纬度]，用于地图城市标记
  spots: Spot[];
}

export interface Province {
  id: string; // 与地图 GeoJSON 的 name 对应
  mapName: string;
  name: string;
  short: string;
  intro: string;
  theme: string; // 省份主题色（城市卡色块）
  cities: string[]; // city ids
}

export const travelers: Traveler[] = [
  {
    id: "lan",
    name: "mopus",
    city: "上海",
    color: "#2E4A45",
    pace: "睡到自然醒，一天两三个地方就好",
    interests: ["古城老街", "咖啡与书店", "湖边发呆"],
  },
  {
    id: "yu",
    name: "manpt",
    city: "杭州",
    color: "#C2402A",
    pace: "行程可以满一点，想吃遍当地",
    interests: ["地道小吃", "爬山徒步", "拍照打卡"],
  },
];

export const trip = {
  name: "十月往南走",
  dates: "2026年10月2日 - 10月8日",
  days: 7,
  budget: 4500,
  status: "正在探索目的地",
};

export const provinces: Province[] = [
  {
    id: "yunnan",
    mapName: "云南省",
    name: "云南",
    short: "滇",
    intro: "高原湖泊、古城与雪山，节奏天然慢半拍。",
    theme: "#7A9E8E",
    cities: ["dali", "lijiang", "kunming"],
  },
  {
    id: "sichuan",
    mapName: "四川省",
    name: "四川",
    short: "川",
    intro: "盆地里的烟火气，吃是第一要紧事。",
    theme: "#C2836A",
    cities: ["chengdu", "leshan"],
  },
  {
    id: "fujian",
    mapName: "福建省",
    name: "福建",
    short: "闽",
    intro: "山海之间的侨乡，寺庙、骑楼与古早味。",
    theme: "#6E8CA8",
    cities: ["quanzhou", "xiamen", "fuzhou"],
  },
  {
    id: "chongqing",
    mapName: "重庆市",
    name: "重庆",
    short: "渝",
    intro: "8D 立体山城，火锅与江景都不讲道理。",
    theme: "#8C7A9B",
    cities: ["chongqing"],
  },
  {
    id: "guizhou",
    mapName: "贵州省",
    name: "贵州",
    short: "黔",
    intro: "瀑布、苗寨与酸汤，夏天的避暑答案。",
    theme: "#7A8C5E",
    cities: ["guiyang"],
  },
  {
    id: "guangxi",
    mapName: "广西壮族自治区",
    name: "广西",
    short: "桂",
    intro: "喀斯特山水甲天下，米粉江湖深不可测。",
    theme: "#5E8C7A",
    cities: ["guilin"],
  },
];

export const cities: City[] = [
  {
    id: "dali",
    provinceId: "yunnan",
    name: "大理",
    pinyin: "DALI",
    tagline: "苍山洱海之间，时间会自动调慢。",
    bestSeason: "3-5月 / 9-11月",
    days: "3-4天",
    budget: "¥1200-1800/人",
    pace: ["松弛", "湖边", "古城"],
    coords: [100.23, 25.59],
    spots: [
      { id: "dali-s1", name: "大理古城", type: "景点", hours: 3, cost: 0, note: "人民路逛小店，傍晚五华楼看苍山日落" },
      { id: "dali-s2", name: "洱海生态廊道骑行", type: "体验", hours: 4, cost: 40, note: "才村码头到喜洲一段最美，租电动车省力" },
      { id: "dali-s3", name: "喜洲古镇", type: "景点", hours: 3, cost: 0, note: "白族民居与稻田，转角楼拍照要排队" },
      { id: "dali-s4", name: "苍山感通索道", type: "景点", hours: 4, cost: 110, note: "清碧溪步道平缓，带件外套山上风大" },
      { id: "dali-s5", name: "乳扇与喜洲粑粑", type: "美食", hours: 1, cost: 25, note: "烤乳扇蘸玫瑰糖，粑粑要吃现出炉的" },
      { id: "dali-s6", name: "白族扎染手作", type: "体验", hours: 2, cost: 88, note: "周城村老店，自己染一块方巾带走" },
    ],
  },
  {
    id: "lijiang",
    provinceId: "yunnan",
    name: "丽江",
    pinyin: "LIJIANG",
    tagline: "雪山下的古城，热闹与清净只隔一条巷子。",
    bestSeason: "4-5月 / 9-10月",
    days: "2-3天",
    budget: "¥1000-1500/人",
    pace: ["古城", "雪山", "打卡"],
    coords: [100.23, 26.88],
    spots: [
      { id: "lj-s1", name: "丽江古城", type: "景点", hours: 3, cost: 0, note: "清晨七点的四方街才是它本来的样子" },
      { id: "lj-s2", name: "玉龙雪山", type: "景点", hours: 6, cost: 280, note: "大索道票提前三天抢，氧气瓶山下买" },
      { id: "lj-s3", name: "束河古镇", type: "景点", hours: 2, cost: 0, note: "比大研安静，适合找家咖啡馆坐着" },
    ],
  },
  {
    id: "kunming",
    provinceId: "yunnan",
    name: "昆明",
    pinyin: "KUNMING",
    tagline: "春城适合当中转站，也值得为它留一天。",
    bestSeason: "全年，11-3月有红嘴鸥",
    days: "1-2天",
    budget: "¥500-800/人",
    pace: ["中转", "花市", "米线"],
    coords: [102.83, 24.88],
    spots: [
      { id: "km-s1", name: "斗南花市", type: "体验", hours: 2, cost: 30, note: "晚八点后鲜切花论斤卖，十块钱抱一束" },
      { id: "km-s2", name: "翠湖公园", type: "景点", hours: 2, cost: 0, note: "冬天喂红嘴鸥，顺路逛云南大学老校区" },
      { id: "km-s3", name: "过桥米线", type: "美食", hours: 1, cost: 38, note: "桥香园或建新园，先下肉片再下米线" },
    ],
  },
  {
    id: "chengdu",
    provinceId: "sichuan",
    name: "成都",
    pinyin: "CHENGDU",
    tagline: "一座把「巴适」写进日常的城市。",
    bestSeason: "3-6月 / 9-11月",
    days: "3-4天",
    budget: "¥1300-2000/人",
    pace: ["美食", "松弛", "茶馆"],
    coords: [104.07, 30.57],
    spots: [
      { id: "cd-s1", name: "大熊猫繁育研究基地", type: "景点", hours: 4, cost: 55, note: "一定赶早，七点半开园直冲月亮产房" },
      { id: "cd-s2", name: "宽窄巷子", type: "景点", hours: 2, cost: 0, note: "商业化但第一次来还是值得走一圈" },
      { id: "cd-s3", name: "人民公园鹤鸣茶社", type: "体验", hours: 2, cost: 30, note: "一碗盖碗茶坐一下午，体验采耳另加钱" },
      { id: "cd-s4", name: "玉林路小酒馆与串串", type: "美食", hours: 2, cost: 80, note: "串串按签签称重，冰粉必点" },
      { id: "cd-s5", name: "都江堰", type: "景点", hours: 5, cost: 80, note: "高铁半小时到离堆公园，看两千年水利工程" },
    ],
  },
  {
    id: "leshan",
    provinceId: "sichuan",
    name: "乐山",
    pinyin: "LESHAN",
    tagline: "为了吃也值得专门来一趟的小城。",
    bestSeason: "春秋最佳",
    days: "1-2天",
    budget: "¥400-600/人",
    pace: ["美食", "大佛"],
    coords: [103.77, 29.55],
    spots: [
      { id: "ls-s1", name: "乐山大佛", type: "景点", hours: 3, cost: 80, note: "栈道排队久，也可以坐船远观全貌" },
      { id: "ls-s2", name: "跷脚牛肉", type: "美食", hours: 1, cost: 45, note: "苏稽镇的最正宗，汤鲜而不膻" },
      { id: "ls-s3", name: "甜皮鸭与钵钵鸡", type: "美食", hours: 1, cost: 35, note: "张公桥好吃街一站式解决" },
    ],
  },
  {
    id: "quanzhou",
    provinceId: "fujian",
    name: "泉州",
    pinyin: "QUANZHOU",
    tagline: "半城烟火半城仙，宋元中国的世界海洋商贸中心。",
    bestSeason: "10-12月 / 3-5月",
    days: "2-3天",
    budget: "¥800-1200/人",
    pace: ["古城", "寺庙", "小吃"],
    coords: [118.68, 24.93],
    spots: [
      { id: "qz-s1", name: "开元寺", type: "景点", hours: 2, cost: 0, note: "东西塔下看宋代石刻，桑葚红时最美" },
      { id: "qz-s2", name: "西街与钟楼", type: "景点", hours: 2, cost: 0, note: "骑楼老街，天台机位拍双塔同框" },
      { id: "qz-s3", name: "蟳埔村簪花", type: "体验", hours: 2, cost: 40, note: "簪花围造型拍照，渔村顺路看蚝壳厝" },
      { id: "qz-s4", name: "面线糊与醋肉", type: "美食", hours: 1, cost: 20, note: "早餐标配，加醋肉、大肠和油条" },
      { id: "qz-s5", name: "清源山", type: "景点", hours: 3, cost: 55, note: "老君岩下喝功夫茶，本地人晨练路线" },
    ],
  },
  {
    id: "xiamen",
    provinceId: "fujian",
    name: "厦门",
    pinyin: "XIAMEN",
    tagline: "海岛、骑楼与文艺小店的老牌组合。",
    bestSeason: "10-12月",
    days: "2-3天",
    budget: "¥1000-1600/人",
    pace: ["海岛", "文艺", "松弛"],
    coords: [118.09, 24.48],
    spots: [
      { id: "xm-s1", name: "鼓浪屿", type: "景点", hours: 5, cost: 35, note: "船票提前买，日光岩看全岛红屋顶" },
      { id: "xm-s2", name: "沙坡尾", type: "体验", hours: 2, cost: 0, note: "老渔港改造的艺术西区，傍晚最好看" },
      { id: "xm-s3", name: "八市海鲜", type: "美食", hours: 2, cost: 90, note: "第八市场现买现加工，酱油水杂鱼必点" },
    ],
  },
  {
    id: "fuzhou",
    provinceId: "fujian",
    name: "福州",
    pinyin: "FUZHOU",
    tagline: "三山两塔一条江，被低估的省会。",
    bestSeason: "10-12月",
    days: "1-2天",
    budget: "¥600-900/人",
    pace: ["古巷", "温泉"],
    coords: [119.3, 26.08],
    spots: [
      { id: "fz-s1", name: "三坊七巷", type: "景点", hours: 3, cost: 0, note: "衣锦坊、文儒坊慢慢走，冰心故居在南后街" },
      { id: "fz-s2", name: "佛跳墙与肉燕", type: "美食", hours: 1, cost: 120, note: "聚春园吃一盅佛跳墙，肉燕当点心" },
    ],
  },
  {
    id: "chongqing",
    provinceId: "chongqing",
    name: "重庆",
    pinyin: "CHONGQING",
    tagline: "导航会迷路，但胃永远不会。",
    bestSeason: "3-5月 / 9-11月",
    days: "3-4天",
    budget: "¥1200-1800/人",
    pace: ["山城", "火锅", "夜景"],
    coords: [106.55, 29.56],
    spots: [
      { id: "cq-s1", name: "洪崖洞", type: "景点", hours: 2, cost: 0, note: "晚上亮灯后从千厮门大桥拍全景" },
      { id: "cq-s2", name: "长江索道", type: "体验", hours: 1, cost: 20, note: "南站排队人少，黄昏时分过江" },
      { id: "cq-s3", name: "山城步道", type: "体验", hours: 3, cost: 0, note: "第三步道最有味道，穿舒服的鞋" },
      { id: "cq-s4", name: "防空洞火锅", type: "美食", hours: 2, cost: 100, note: "洞子里吃火锅，微辣是外地人上限" },
      { id: "cq-s5", name: "李子坝轻轨穿楼", type: "景点", hours: 1, cost: 2, note: "观景台拍列车进楼，顺路坐二号线" },
    ],
  },
  {
    id: "guiyang",
    provinceId: "guizhou",
    name: "贵阳",
    pinyin: "GUIYANG",
    tagline: "酸汤与折耳根的主场。",
    bestSeason: "6-8月避暑",
    days: "2天",
    budget: "¥700-1000/人",
    pace: ["美食", "避暑"],
    coords: [106.63, 26.65],
    spots: [
      { id: "gy-s1", name: "青岩古镇", type: "景点", hours: 3, cost: 10, note: "卤猪脚配糕粑稀饭是标配" },
      { id: "gy-s2", name: "酸汤鱼", type: "美食", hours: 1, cost: 70, note: "老凯里酸汤鱼，红酸汤泡饭能吃三碗" },
    ],
  },
  {
    id: "guilin",
    provinceId: "guangxi",
    name: "桂林",
    pinyin: "GUILIN",
    tagline: "山水是明信片，米粉是日常。",
    bestSeason: "4-10月",
    days: "2-3天",
    budget: "¥900-1400/人",
    pace: ["山水", "漂流"],
    coords: [110.29, 25.27],
    spots: [
      { id: "gl-s1", name: "漓江竹筏", type: "体验", hours: 3, cost: 120, note: "杨堤到兴坪段，二十元人民币取景地" },
      { id: "gl-s2", name: "桂林米粉", type: "美食", hours: 1, cost: 12, note: "卤菜粉干捞，锅烧脆皮都要加" },
    ],
  },
];

export const cityById = (id: string) => cities.find((c) => c.id === id);
export const provinceById = (id: string) => provinces.find((p) => p.id === id);

// 双人投票：lan = mopus，yu = manpt
export const votes: Record<string, { lan: Vote; yu: Vote }> = {
  dali: { lan: "want", yu: "want" },
  quanzhou: { lan: "want", yu: "want" },
  chengdu: { lan: "maybe", yu: "want" },
  lijiang: { lan: "no", yu: "maybe" },
  kunming: { lan: "maybe", yu: "maybe" },
  xiamen: { lan: "want", yu: "maybe" },
  chongqing: { lan: "maybe", yu: "want" },
  leshan: { lan: "no", yu: "want" },
  fuzhou: { lan: "maybe", yu: "no" },
  guiyang: { lan: "no", yu: "no" },
  guilin: { lan: "maybe", yu: "maybe" },
};

export interface MatchResult {
  cityId: string;
  reasons: string[];
  fit: { pace: string; budget: string; season: string };
}

export const matches: MatchResult[] = [
  {
    cityId: "dali",
    reasons: [
      "两个人都把它放进了「很想去」",
      "mopus 想要的湖边发呆，manpt 想要的骑行拍照，洱海一条廊道全满足",
      "十月正是大理最好的季节，机票还没涨到离谱",
    ],
    fit: { pace: "松弛为主，可加一天苍山", budget: "人均约 ¥1500，低于预算上限", season: "10月 15-22°C，晴多雨少" },
  },
  {
    cityId: "quanzhou",
    reasons: [
      "两个人都把它放进了「很想去」",
      "manpt 的小吃清单（面线糊、醋肉、姜母鸭）密度全城最高",
      "mopus 喜欢的古城老街，西街和开元寺步行可达",
    ],
    fit: { pace: "古城慢逛 + 穿插小吃", budget: "人均约 ¥1000，最省钱的选项", season: "10月 20-28°C，偶有阵雨" },
  },
];

// 行程画布初始数据（目的地：大理，5 天）
export interface PlanItem {
  spotId: string;
  day: number; // 0 = 未安排（在候选池）
  order: number;
}

export const planSeed: PlanItem[] = [
  { spotId: "dali-s1", day: 1, order: 0 },
  { spotId: "dali-s5", day: 1, order: 1 },
  { spotId: "dali-s2", day: 2, order: 0 },
  { spotId: "dali-s3", day: 2, order: 1 },
  { spotId: "dali-s4", day: 3, order: 0 },
  { spotId: "dali-s6", day: 0, order: 0 },
];

export const planMeta = {
  cityId: "dali",
  days: ["10月2日 周五", "10月3日 周六", "10月4日 周日", "10月5日 周一", "10月6日 周二"],
  // 每天建议的活动时长上限（小时），超过则提示过满
  dayCapacity: 8,
};

export const todos = [
  { id: "t1", text: "订上海/杭州到大理的机票（比价后各自下单）", done: true, owner: "lan" },
  { id: "t2", text: "订才村码头附近民宿两晚", done: true, owner: "yu" },
  { id: "t3", text: "苍山索道票提前一天在小程序买", done: false, owner: "lan" },
  { id: "t4", text: "租电动车问清楚续航和押金", done: false, owner: "yu" },
  { id: "t5", text: "扎染体验提前打电话约下午场", done: false, owner: "lan" },
];
