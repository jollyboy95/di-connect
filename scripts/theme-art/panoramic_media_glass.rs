
//! Offline decorative material only. Does not paint live data or map content.
use std::{env,fs,io::{BufWriter,Write}};
fn sd(x:f32,y:f32,w:f32,h:f32,r:f32)->f32 {
    let (dx,dy)=((x-w*0.5).abs()-w*0.5+r,(y-h*0.5).abs()-h*0.5+r);
    dx.max(0.).hypot(dy.max(0.))+dx.max(dy).min(0.)-r
}
fn pixel(x:f32,y:f32,w:f32,h:f32,r:f32)->[f32;4] {
    let d=sd(x,y,w,h,r);
    if d>=0. { return [0.;4] }
    let u=x/w; let v=y/h;
    let satin=(1.-v).powi(3);
    let ridge=(-((d+0.36)/0.38).powi(2)).exp();
    let inset=(-((d+1.8)/0.63).powi(2)).exp();
    let sweep=(-((u-0.23-0.13*v)/0.27).powi(2)).exp();
    let rim=ridge*(0.31+0.56*sweep)*(1.-0.78*v);
    let grain=(((x.floor() as u32).wrapping_mul(0x9e3779b9)
        ^ (y.floor() as u32).wrapping_mul(0x85ebca6b)).rotate_left(11)%17) as f32 / 16. - 0.5;
    [8.+19.*satin+12.*sweep*satin+103.*rim-5.*inset+0.9*grain,
     20.+22.*satin+15.*sweep*satin+116.*rim-8.*inset+0.9*grain,
     33.+27.*satin+21.*sweep*satin+126.*rim-11.*inset+0.9*grain,
     246.+4.*v+4.*ridge]
}
fn render(w:usize,h:usize,scale:f32)->Vec<u8>{
    let mut out=Vec::with_capacity(w*h*4);
    for y in 0..h { for x in 0..w {
        let mut sum=[0.;4];
        for sy in 0..4 { for sx in 0..4 {
            let p=pixel((x as f32+(sx as f32+0.5)/4.)/scale,(y as f32+(sy as f32+0.5)/4.)/scale,
                w as f32/scale,h as f32/scale,14.);
            for c in 0..3 {sum[c]+=p[c]*p[3];} sum[3]+=p[3];
        }}
        for c in 0..3 {out.push(if sum[3]==0. {0} else {(sum[c]/sum[3]).round().clamp(0.,255.) as u8});}
        out.push((sum[3]/16.).round().clamp(0.,255.) as u8);
    }}
    out
}
fn main()->std::io::Result<()> {
    let out=env::args().nth(1).expect("output directory");
    for (size,h) in [(1,67),(2,67),(1,75),(2,75)] {
        let name=format!("{out}/media-{h}-{size}x.rgba");
        let bytes=render(227*size,h*size,size as f32);
        BufWriter::new(fs::File::create(name)?).write_all(&bytes)?;
    }
    Ok(())
}
#[test]
fn exact_geometry(){
    for (s,h) in [(1,67),(2,67),(1,75),(2,75)] {
        let w=227*s; let h=h*s; let p=render(w,h,s as f32);
        assert_eq!(p.len(),w*h*4);
        for (x,y) in [(0,0),(w-1,0),(0,h-1),(w-1,h-1)] {assert_eq!(p[(y*w+x)*4+3],0);}
        assert!(p[((h/2)*w+w/2)*4+3]>=246);
        assert_eq!(p,render(w,h,s as f32));
    }
}

