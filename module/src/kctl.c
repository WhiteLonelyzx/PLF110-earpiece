
typedef unsigned int u32;
typedef unsigned long u64;
typedef long s64;
typedef unsigned char u8;

struct snd_ctl_elem_id {
  unsigned int numid;
  unsigned int iface;
  unsigned int device;
  unsigned int subdevice;
  unsigned char name[44];
  unsigned int index;
};
struct snd_ctl_elem_list {
  unsigned int offset, space, used, count;
  struct snd_ctl_elem_id *pids;
  unsigned char reserved[50];
};
struct snd_ctl_elem_info {
  struct snd_ctl_elem_id id;
  unsigned int type, access, count, owner;
  union {
    struct { long min, max, step; } integer;
    struct { long long min, max, step; } integer64;
    struct { unsigned int items, item; char name[64]; u64 names_ptr; unsigned int names_length; } enumerated;
    unsigned char reserved[128];
  } value;
  unsigned char reserved[64];
};
struct snd_ctl_elem_value {
  struct snd_ctl_elem_id id;
  unsigned int indirect;
  union {
    long value[128];
    long long value64[64];
    unsigned int item[128];
    unsigned char data[512];
  } value;
  unsigned char reserved[128];
};

typedef char check_id[sizeof(struct snd_ctl_elem_id)==64?1:-1];
typedef char check_list[sizeof(struct snd_ctl_elem_list)==80?1:-1];
typedef char check_info[sizeof(struct snd_ctl_elem_info)==272?1:-1];
typedef char check_value[sizeof(struct snd_ctl_elem_value)==1224?1:-1];

#define IOC(dir,type,nr,size) (((dir)<<30)|((type)<<8)|(nr)|((size)<<16))
#define IOWR(type,nr,size) IOC(3,type,nr,sizeof(size))
#define CTL_LIST  IOWR('U',0x10,struct snd_ctl_elem_list)
#define CTL_INFO  IOWR('U',0x11,struct snd_ctl_elem_info)
#define CTL_READ  IOWR('U',0x12,struct snd_ctl_elem_value)
#define CTL_WRITE IOWR('U',0x13,struct snd_ctl_elem_value)

#define O_RDWR 2
#define AT_FDCWD -100

static long sc(long n, long a, long b, long c, long d) {
  register long x8 __asm__("x8") = n;
  register long x0 __asm__("x0") = a;
  register long x1 __asm__("x1") = b;
  register long x2 __asm__("x2") = c;
  register long x3 __asm__("x3") = d;
  __asm__ volatile("svc #0" : "+r"(x0) : "r"(x8), "r"(x1), "r"(x2), "r"(x3) : "memory");
  return x0;
}
static int sys_open(const char *p, int flags) { return (int)sc(56, AT_FDCWD, (long)p, flags, 0); }
static long sys_ioctl(int fd, unsigned long req, void *arg) { return sc(29, fd, (long)req, (long)arg, 0); }
static long sys_write(int fd, const char *p, u32 n) { return sc(64, fd, (long)p, n, 0); }

static unsigned long slen(const char *s){ unsigned long n=0; while(s[n]) n++; return n; }
static void out(const char *s){ sys_write(1, s, (u32)slen(s)); }
static void outn(long v){
  char b[32]; int i=0; unsigned long u;
  if(v<0){ out("-"); u=(unsigned long)(-v); } else u=(unsigned long)v;
  if(u==0){ out("0"); return; }
  while(u && i<31){ b[i++]=(char)('0'+u%10); u/=10; }
  char r[32]; int j=0; while(i>0) r[j++]=b[--i];
  sys_write(1, r, (u32)j);
}
static int streq(const char*a,const char*b){ while(*a&&*b){ if(*a!=*b) return 0; a++; b++; } return *a==*b; }
static int strhas(const char*h,const char*n){ unsigned long hl=slen(h), nl=slen(n); if(nl==0) return 1; if(nl>hl) return 0; for(unsigned long i=0;i+nl<=hl;i++){ unsigned long j=0; while(j<nl&&h[i+j]==n[j]) j++; if(j==nl) return 1;} return 0; }
static long parse_long(const char*s){ long sign=1; if(*s=='-'){sign=-1;s++;} long v=0; while(*s>='0'&&*s<='9'){ v=v*10+(*s-'0'); s++; } return v*sign; }

static int ctlfd=-1;
static struct snd_ctl_elem_id ids[8192];
static struct snd_ctl_elem_list list;
static struct snd_ctl_elem_info info;
static struct snd_ctl_elem_value val;

static int open_ctl(void){
  if(ctlfd>=0) return 0;
  ctlfd=sys_open("/dev/snd/controlC0", O_RDWR);
  if(ctlfd<0){ out("ERR open controlC0: "); outn(ctlfd); out("\n"); return -1; }
  return 0;
}
static int load_list(void){
  list.offset=0; list.space=0; list.used=0; list.count=0; list.pids=0;
  long r=sys_ioctl(ctlfd, CTL_LIST, &list);
  if(r<0){ out("ERR list count: "); outn(r); out("\n"); return -1; }
  if(list.count>8192){ out("too many controls\n"); return -1; }
  list.offset=0; list.space=list.count; list.used=0; list.pids=ids;
  r=sys_ioctl(ctlfd, CTL_LIST, &list);
  if(r<0){ out("ERR list ids: "); outn(r); out("\n"); return -1; }
  return (int)list.used;
}
static int info_of(struct snd_ctl_elem_id *id){
  for(unsigned long i=0;i<sizeof(info);i++) ((u8*)&info)[i]=0;
  info.id=*id;
  long r=sys_ioctl(ctlfd, CTL_INFO, &info);
  return (int)r;
}
static int enum_index(struct snd_ctl_elem_id *id, const char *name){
  if(info_of(id)<0) return -2;
  for(unsigned int i=0;i<info.value.enumerated.items;i++){
    info.value.enumerated.item=i;
    if(sys_ioctl(ctlfd, CTL_INFO, &info)<0) return -2;
    if(streq(info.value.enumerated.name, name)) return (int)i;
  }
  return -1;
}
static int get_value(struct snd_ctl_elem_id *id){
  for(unsigned long i=0;i<sizeof(val);i++) ((u8*)&val)[i]=0;
  val.id=*id;
  if(sys_ioctl(ctlfd, CTL_READ, &val)<0) return -1;
  if(info_of(id)<0) return -1;
  if(info.type==3){
    unsigned int idx=val.value.item[0];
    info.value.enumerated.item=idx;
    if(sys_ioctl(ctlfd, CTL_INFO, &info)==0) out(info.value.enumerated.name);
    else { out("idx"); outn((long)idx); }
  } else if(info.type==2){
    outn(val.value.value[0]);
  } else if(info.type==1){
    outn((long)(val.value.value[0]!=0));
  } else {
    out("type"); outn((long)info.type);
  }
  return 0;
}
static int find(const char *name){
  int n=load_list(); if(n<0) return -1;
  for(int i=0;i<n;i++) if(streq((char*)ids[i].name, name)) return i;
  return -1;
}
static int cmd_list(const char *filter){
  int n=load_list(); if(n<0) return 1;
  for(int i=0;i<n;i++){
    if(filter && !strhas((char*)ids[i].name, filter)) continue;
    outn((long)ids[i].numid); out(" "); out((char*)ids[i].name);
    if(info_of(&ids[i])==0){
      out(" [t"); outn((long)info.type);
      if(info.type==3){ out(" items="); outn((long)info.value.enumerated.items); }
      out("]");
    }
    out(" = ");
    get_value(&ids[i]);
    out("\n");
  }
  return 0;
}
static int cmd_enum(const char *name){
  int i=find(name); if(i<0){ out("no such control\n"); return 2; }
  if(info_of(&ids[i])<0){ out("info failed\n"); return 2; }
  out((char*)ids[i].name); out(" type="); outn((long)info.type); out("\n");
  if(info.type==3){
    for(unsigned int k=0;k<info.value.enumerated.items;k++){
      info.value.enumerated.item=k;
      if(sys_ioctl(ctlfd, CTL_INFO, &info)==0){ outn((long)k); out(": "); out(info.value.enumerated.name); out("\n"); }
    }
  } else { out("min="); outn(info.value.integer.min); out(" max="); outn(info.value.integer.max); out(" step="); outn(info.value.integer.step); out("\n"); }
  return 0;
}
static int cmd_get(const char *name){
  int i=find(name); if(i<0){ out("no such control: "); out(name); out("\n"); return 2; }
  out((char*)ids[i].name); out(" = ");
  if(get_value(&ids[i])<0){ out("(read failed)\n"); return 2; }
  out("\n"); return 0;
}
static int cmd_set(const char *name, const char *v){
  int i=find(name); if(i<0){ out("no such control: "); out(name); out("\n"); return 2; }
  if(info_of(&ids[i])<0){ out("info failed\n"); return 2; }
  for(unsigned long k=0;k<sizeof(val);k++) ((u8*)&val)[k]=0;
  val.id=ids[i];
  if(info.type==3){
    int idx=enum_index(&ids[i], v);
    if(idx<0){ out("no such enum value: "); out(v); out("\n"); return 3; }
    val.value.item[0]=(unsigned int)idx;
  } else if(info.type==2){
    val.value.value[0]=parse_long(v);
  } else if(info.type==1){
    val.value.value[0]=(streq(v,"1")||streq(v,"on")||streq(v,"true"))?1:0;
  } else { out("unsupported type\n"); return 3; }
  long r=sys_ioctl(ctlfd, CTL_WRITE, &val);
  if(r<0){ out("set failed: "); outn(r); out("\n"); return 4; }
  out("OK "); out(name); out(" <- "); out(v); out("\n");
  return 0;
}
static int run(int argc, char **argv){
  if(argc<2){ out("usage: kctl list [filter] | get <name> | enum <name> | set <name> <value>\n"); return 1; }
  if(open_ctl()<0) return 1;
  if(streq(argv[1],"list")) return cmd_list(argc>2?argv[2]:0);
  if(streq(argv[1],"get")) return argc>2?cmd_get(argv[2]):1;
  if(streq(argv[1],"enum")) return argc>2?cmd_enum(argv[2]):1;
  if(streq(argv[1],"set")) return argc>3?cmd_set(argv[2],argv[3]):1;
  out("unknown command\n"); return 1;
}
int main(int argc, char **argv);
__attribute__((naked,noreturn)) void _start(void){
  __asm__ volatile(
    "mov x0, sp\n"
    "ldr x1, [x0]\n"
    "add x2, x0, #8\n"
    "mov x0, x1\n"
    "mov x1, x2\n"
    "bl main\n"
    "mov x8, #93\n"
    "svc #0\n"
  );
}
int main(int argc, char **argv){ return run(argc, argv); }
