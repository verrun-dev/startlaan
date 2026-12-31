// Local vector illustration. The same landscape frames the two sides of the service.
export default function Landscape() {
  function house(x:number,y:number,scale:number,wall:string,side:string,roof:string) {
    return <g transform={`translate(${x} ${y}) scale(${scale})`}>
      <path d="M0 0v-50l31-32 31 32V0Z" fill={wall}/>
      <path d="M62-50h47V0H62z" fill={side}/>
      <path d="M29-82h52l34 34H61z" fill={roof}/>
      <path d="M-4-48l35-36 34 36" fill="none" stroke={roof} strokeWidth="5"/>
      <path d="M68-77v-14h10v25" fill={roof}/>
      <path fill="#304f47" d="M25 0v-28h13V0z"/>
      {[12,50,75,96].map(w=><g key={w} fill="#fff6d4">
        <path d={`M${w-5}-35h10v15h-10z`}/>
        <path stroke={side} d={`M${w}-35v15m-5-8h10`}/>
      </g>)}
      <path fill="#fff6d4" d="M27-58h9v12h-9z"/>
    </g>
  }
  function tree(x:number,y:number,s:number,c:string) {
    return <g key={x} transform={`translate(${x} ${y}) scale(${s})`} fill={c}>
      <path d="M-2 0v-12h-18l12-24h-8l11-20h-7l12-31 13 31H6l10 20H9l12 24H2V0z"/>
    </g>
  }
  return <svg aria-hidden="true" viewBox="0 0 615 204" className="landscape" preserveAspectRatio="xMaxYMax meet">
    <circle cx="440" cy="66" r="44" fill="#ffd992"/>
    <path d="M0 179Q70 151 128 135T243 86Q271 68 302 84L399 118Q450 108 520 62Q565 30 615 44V210H0" fill="#c6e3dc"/>
    <path d="M0 191Q105 154 218 158Q280 154 352 113Q389 91 442 111Q527 133 615 72V204H0" fill="#94c6b8"/>
    <path d="M165 180Q232 119 334 144T615 106V204H81" fill="#669e87"/>
    <g fill="none" stroke="#24534b" strokeWidth="2" strokeLinecap="round">
      <path d="M188 60q8 0 12 6 3-8 12-9m4-11q6 0 9 4 3-5 9-6m-7 27q5-1 8 3 2-6 8-6"/>
    </g>
    {tree(249,167,.69,'#3e806e')}{tree(266,163,.97,'#397362')}
    {house(295,164,.76,'#fff4dc','#e6bd87','#9b523c')}
    {tree(484,139,.85,'#346453')}{tree(516,143,1.21,'#275a4f')}
    {house(524,145,.72,'#f7c46c','#cd8e50','#27544e')}
    <path d="M50 204Q165 150 252 154T435 167T615 128V204" fill="#7aaa78"/>
    {house(386,183,1.08,'#c85237','#9e402f','#183f3e')}
    {house(187,193,.66,'#ecab46','#cb753f','#254f4c')}
    {tree(160,202,.82,'#397660')}{tree(180,199,.61,'#275c4e')}
    {tree(364,190,1.15,'#1f594b')}{tree(340,190,.76,'#2e6655')}
    {tree(567,192,1.04,'#2d6454')}{tree(601,186,1.44,'#1e5349')}
    <path d="M75 204q72-36 199-12 95 11 247-15 66-13 94-8v35" fill="#407e63"/>
    <path d="M429 183q-45 4-25 10t-28 11h51q21-7 0-11t11-10z" fill="#e6d6ac"/>
  </svg>
}
