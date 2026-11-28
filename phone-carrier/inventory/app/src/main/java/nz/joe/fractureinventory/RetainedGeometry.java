package nz.joe.fractureinventory;

import java.nio.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/** Connected formations from admitted graph edges. No proximity-based or hidden joins. */
final class RetainedGeometry {
    static final class Decoded {final float[] xyz,footprints;final int[] edges,references;final long[] epochs;Decoded(float[] p,int[] e,int[] r,long[] t,float[] f){xyz=p;edges=e;references=r;epochs=t;footprints=f;}}
    static Decoded decode(byte[] input){ByteBuffer b=ByteBuffer.wrap(input).order(ByteOrder.LITTLE_ENDIAN);if(b.remaining()<12)throw new IllegalArgumentException("Incomplete coordinate graph");int version=b.getInt(),n=b.getInt(),e=b.getInt();int stride=version==1?12:version==2?24:version==3?28:0;if(stride==0||n<0||e<0||12L+(long)n*stride+(long)e*8!=input.length)throw new IllegalArgumentException("Unsupported or incomplete coordinate graph");float[] xyz=new float[Math.multiplyExact(n,3)];int[] refs=version==3?new int[n]:null;long[] epochs=version>1?new long[n]:null;float[] footprints=version>1?new float[n]:null;for(int i=0;i<n;i++){for(int a=0;a<3;a++){float v=b.getFloat();if(!Float.isFinite(v))throw new IllegalArgumentException("Nonfinite source coordinate");xyz[i*3+a]=v;}if(version>1){footprints[i]=b.getFloat();epochs[i]=b.getLong();}if(version==3)refs[i]=b.getInt();}int[] edges=new int[Math.multiplyExact(e,2)];for(int i=0;i<edges.length;i++){edges[i]=b.getInt();if(edges[i]<0||edges[i]>=n)throw new IllegalArgumentException("Unbound graph endpoint");}return new Decoded(xyz,edges,refs,epochs,footprints);}
    static final class Photometric {final boolean equivalent;final double gain,bias,maxResidual;Photometric(boolean e,double g,double b,double r){equivalent=e;gain=g;bias=b;maxResidual=r;}}
    static Photometric photometric(byte[] basis,ByteBuffer current,int base,int rowStride,int pixelStride,int width,int height){if(basis.length!=width*height||basis.length==0)return new Photometric(false,1,0,Double.NaN);int step=Math.max(1,(int)Math.sqrt(basis.length/4096.0));double sx=0,sy=0,sxx=0,sxy=0;int n=0;for(int y=0;y<height;y+=step)for(int x=0;x<width;x+=step){int a=basis[y*width+x]&255,c=current.get(base+y*rowStride+x*pixelStride)&255;if(a<8||a>247||c<8||c>247)continue;sx+=a;sy+=c;sxx+=(double)a*a;sxy+=(double)a*c;n++;}double variance=n>0?sxx-sx*sx/n:0;if(n<64||variance<n*16)return new Photometric(false,1,0,Double.NaN);double gain=(sxy-sx*sy/n)/variance,bias=(sy-gain*sx)/n;if(gain<.25||gain>4||!Double.isFinite(gain))return new Photometric(false,gain,bias,Double.NaN);double max=0;for(int y=0;y<height;y++)for(int x=0;x<width;x++){double expected=gain*(basis[y*width+x]&255)+bias,residual=Math.abs((current.get(base+y*rowStride+x*pixelStride)&255)-expected);max=Math.max(max,residual);if(residual>6)return new Photometric(false,gain,bias,max);}return new Photometric(true,gain,bias,max);}
    static String[] componentSignatures(byte[] binary,String[] identities,int[][] members){Decoded graph=decode(binary);int n=graph.xyz.length/3;if(identities.length!=n)throw new IllegalArgumentException("Source identities differ from coordinate count");int[] owner=new int[n];Arrays.fill(owner,-1);MessageDigest[] digests=new MessageDigest[members.length];try{for(int i=0;i<members.length;i++){digests[i]=MessageDigest.getInstance("SHA-256");for(int node:members[i]){if(node<0||node>=n||owner[node]>=0)throw new IllegalArgumentException("Candidate membership is not a source partition");owner[node]=i;}}int version=ByteBuffer.wrap(binary).order(ByteOrder.LITTLE_ENDIAN).getInt(),stride=version==1?12:version==2?24:28;for(int node=0;node<n;node++)if(owner[node]>=0){MessageDigest d=digests[owner[node]];d.update((identities[node]+"\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));d.update(binary,12+node*stride,stride);}for(int i=0;i<graph.edges.length;i+=2){int a=graph.edges[i],b=graph.edges[i+1];if(owner[a]>=0&&owner[a]==owner[b])digests[owner[a]].update((identities[a]+"|"+identities[b]+"\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));}String[] result=new String[digests.length];for(int i=0;i<result.length;i++){StringBuilder out=new StringBuilder();for(byte v:digests[i].digest())out.append(String.format(Locale.ROOT,"%02x",v&255));result[i]=out.toString();}return result;}catch(java.security.NoSuchAlgorithmException error){throw new IllegalStateException(error);}}
    static final class Alignment {
        final float[] rotation,translation;final int pairs,inliers;final double before,after,scale,angle;final String state;
        Alignment(float[] r,float[] t,int n,int kept,double initial,double error,double ratio,double degrees,String status){rotation=r;translation=t;pairs=n;inliers=kept;before=initial;after=error;scale=ratio;angle=degrees;state=status;}
        boolean admitted(){return "SUPPORTED_RIGID_REALIGNMENT_CANDIDATE".equals(state);}
        float[] apply(float[] p){float[] out=direction(p);for(int a=0;a<3;a++)out[a]+=translation[a];return out;}
        float[] direction(float[] p){float[] out=new float[3];for(int a=0;a<3;a++)for(int b=0;b<3;b++)out[a]+=rotation[a*3+b]*p[b];return out;}
    }
    private static float[] identity3(){return new float[]{1,0,0,0,1,0,0,0,1};}
    static final class ScaleCheck {
        final String state,movement;final double imageRatio,depthRatio,rangeDelta,speed;
        ScaleCheck(String status,String direction,double image,double depth,double delta,double velocity){state=status;movement=direction;imageRatio=image;depthRatio=depth;rangeDelta=delta;speed=velocity;}
    }
    static ScaleCheck verifyScale(double observedPixels,double predictedPixels,double observedMetres,double retainedMetres,double currentRange,double previousRange,double elapsedSeconds){
        if(predictedPixels<30||retainedMetres<.02||!Double.isFinite(observedPixels)||!Double.isFinite(observedMetres)||currentRange<=0)return new ScaleCheck("INSUFFICIENT_OBSERVED_BASELINE","UNRESOLVED",Double.NaN,Double.NaN,Double.NaN,Double.NaN);
        double image=observedPixels/predictedPixels,depth=observedMetres/retainedMetres,delta=currentRange-previousRange;String status=Math.abs(image-1)<=.1&&Math.abs(depth-1)<=.1?"CONSISTENT_WITH_RETAINED_SCALE_AND_CURRENT_POV":"SCALE_OR_CORRESPONDENCE_CONTRADICTION_REFILTER";
        String movement=!Double.isFinite(previousRange)||elapsedSeconds<=0||elapsedSeconds>2?"UNRESOLVED_PRECEDING_POV":delta<-.005?"CLOSER":delta>.005?"FURTHER":"NO_MEASURED_RANGE_CHANGE";return new ScaleCheck(status,movement,image,depth,delta,Double.isFinite(delta)&&elapsedSeconds>0?delta/elapsedSeconds:Double.NaN);
    }
    private static double median(double[] values){if(values.length==0)return Double.NaN;double[] copy=values.clone();Arrays.sort(copy);return copy[copy.length/2];}
    /** Filtered rigid correspondence, with no scale fitting and no mutation of source poses. */
    static Alignment realign(float[] source,float[] retained){
        int n=source.length/3;if(source.length!=retained.length||source.length%3!=0)throw new IllegalArgumentException("Realignment operands differ");
        if(n<24)return new Alignment(identity3(),new float[3],n,0,Double.NaN,Double.NaN,Double.NaN,0,"INSUFFICIENT_DISTRIBUTED_CORRESPONDENCES");
        double[] original=new double[n];float[] translation=new float[3];for(int axis=0;axis<3;axis++){double[] delta=new double[n];for(int i=0;i<n;i++)delta[i]=retained[i*3+axis]-source[i*3+axis];translation[axis]=(float)median(delta);}
        float[] rotation=identity3();boolean[] keep=new boolean[n];Arrays.fill(keep,true);int kept=n;double scale=1;
        for(int turn=0;turn<4;turn++){
            double[] residual=new double[n];for(int i=0;i<n;i++){double total=0,before=0;for(int a=0;a<3;a++){double value=translation[a];for(int b=0;b<3;b++)value+=rotation[a*3+b]*source[i*3+b];double d=value-retained[i*3+a];total+=d*d;d=source[i*3+a]-retained[i*3+a];before+=d*d;}residual[i]=Math.sqrt(total);original[i]=Math.sqrt(before);}
            double cutoff=Math.max(.003,median(residual)*2.5);kept=0;double[] aMean=new double[3],bMean=new double[3];for(int i=0;i<n;i++){keep[i]=residual[i]<=cutoff;if(keep[i]){kept++;for(int a=0;a<3;a++){aMean[a]+=source[i*3+a];bMean[a]+=retained[i*3+a];}}}if(kept<24)break;for(int a=0;a<3;a++){aMean[a]/=kept;bMean[a]/=kept;}
            double[][] covariance=new double[3][3];double sourcePower=0,targetPower=0;for(int i=0;i<n;i++)if(keep[i])for(int a=0;a<3;a++){double av=source[i*3+a]-aMean[a],bv=retained[i*3+a]-bMean[a];sourcePower+=av*av;targetPower+=bv*bv;for(int b=0;b<3;b++)covariance[a][b]+=av*(retained[i*3+b]-bMean[b]);}
            scale=sourcePower>1e-12?Math.sqrt(targetPower/sourcePower):Double.NaN;
            double[][] s=covariance;double trace=s[0][0]+s[1][1]+s[2][2];double[][] eigen={{trace,s[1][2]-s[2][1],s[2][0]-s[0][2],s[0][1]-s[1][0]},{s[1][2]-s[2][1],s[0][0]-s[1][1]-s[2][2],s[0][1]+s[1][0],s[0][2]+s[2][0]},{s[2][0]-s[0][2],s[0][1]+s[1][0],-s[0][0]+s[1][1]-s[2][2],s[1][2]+s[2][1]},{s[0][1]-s[1][0],s[0][2]+s[2][0],s[1][2]+s[2][1],-s[0][0]-s[1][1]+s[2][2]}};double[][] vectors=new double[4][4];for(int a=0;a<4;a++)vectors[a][a]=1;
            for(int iteration=0;iteration<60;iteration++){int p=0,q=1;double largest=0;for(int a=0;a<4;a++)for(int b=a+1;b<4;b++)if(Math.abs(eigen[a][b])>largest){largest=Math.abs(eigen[a][b]);p=a;q=b;}if(largest<1e-12)break;double phi=.5*Math.atan2(2*eigen[p][q],eigen[q][q]-eigen[p][p]),c=Math.cos(phi),d=Math.sin(phi),pp=eigen[p][p],qq=eigen[q][q],pq=eigen[p][q];for(int k=0;k<4;k++)if(k!=p&&k!=q){double kp=eigen[k][p],kq=eigen[k][q];eigen[k][p]=eigen[p][k]=c*kp-d*kq;eigen[k][q]=eigen[q][k]=d*kp+c*kq;}eigen[p][p]=c*c*pp-2*c*d*pq+d*d*qq;eigen[q][q]=d*d*pp+2*c*d*pq+c*c*qq;eigen[p][q]=eigen[q][p]=0;for(int k=0;k<4;k++){double kp=vectors[k][p],kq=vectors[k][q];vectors[k][p]=c*kp-d*kq;vectors[k][q]=d*kp+c*kq;}}
            int best=0;for(int a=1;a<4;a++)if(eigen[a][a]>eigen[best][best])best=a;double w=vectors[0][best],x=vectors[1][best],y=vectors[2][best],z=vectors[3][best];rotation=new float[]{(float)(1-2*(y*y+z*z)),(float)(2*(x*y-z*w)),(float)(2*(x*z+y*w)),(float)(2*(x*y+z*w)),(float)(1-2*(x*x+z*z)),(float)(2*(y*z-x*w)),(float)(2*(x*z-y*w)),(float)(2*(y*z+x*w)),(float)(1-2*(x*x+y*y))};for(int a=0;a<3;a++){double value=bMean[a];for(int b=0;b<3;b++)value-=rotation[a*3+b]*aMean[b];translation[a]=(float)value;}
        }
        double[] residual=new double[n];double[] low={Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY},high={Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY};for(int i=0;i<n;i++){double error=0;for(int a=0;a<3;a++){double v=translation[a];for(int b=0;b<3;b++)v+=rotation[a*3+b]*source[i*3+b];double d=v-retained[i*3+a];error+=d*d;if(keep[i]){low[a]=Math.min(low[a],source[i*3+a]);high[a]=Math.max(high[a],source[i*3+a]);}}residual[i]=Math.sqrt(error);}double initial=median(original),after=median(residual);double[] span={high[0]-low[0],high[1]-low[1],high[2]-low[2]};Arrays.sort(span);double movement=Math.sqrt(translation[0]*translation[0]+translation[1]*translation[1]+translation[2]*translation[2]),angle=Math.toDegrees(Math.acos(Math.max(-1,Math.min(1,(rotation[0]+rotation[4]+rotation[8]-1)/2.0))));
        String state=kept<24||kept<n*.6||span[1]<.03?"DEGENERATE_OR_INCONSISTENT_SUPPORT":!Double.isFinite(scale)||Math.abs(scale-1)>.04?"SCALE_CONTRADICTION_REFILTER_REQUIRED":movement>.04||angle>8?"CORRECTION_OUTSIDE_BOUNDED_HYPOTHESIS":initial<.001?"ALREADY_ALIGNED":after>.005||after>initial*.7?"NO_VERIFIED_RESIDUAL_IMPROVEMENT":"SUPPORTED_RIGID_REALIGNMENT_CANDIDATE";
        return new Alignment(rotation,translation,n,kept,initial,after,scale,angle,state);
    }
    static final class Candidate {
        final String identity;final List<String> children,derivedFrom;
        Candidate(String id,List<String> contained,List<String> source){identity=id;children=Collections.unmodifiableList(new ArrayList<>(contained));derivedFrom=Collections.unmodifiableList(new ArrayList<>(source));}
    }
    static final class Population {
        final String identity,pattern;final List<String> ordered;final double gapVariation,transverseRatio;
        Population(String id,String relation,List<String> members,double variation,double transverse){identity=id;pattern=relation;ordered=Collections.unmodifiableList(new ArrayList<>(members));gapVariation=variation;transverseRatio=transverse;}
    }
    static final class Threading {
        final List<String> current;final List<Candidate> created;final List<Population> populations;final int containers,maxDepth;
        Threading(List<String> ids,List<Candidate> added,List<Population> groups,int c,int depth){current=ids;created=added;populations=groups;containers=c;maxDepth=depth;}
    }
    /** One ordered owner commits identities after independent component reads return.
     * Containment follows admitted adjacency, never similarity or a guessed object name. */
    static final class CandidateThreads {
        final Map<String,String> nodeOwner=new HashMap<>();final Map<String,Candidate> definitions=new LinkedHashMap<>();
        private final ArrayList<Candidate> uncommitted=new ArrayList<>();void committed(){uncommitted.clear();}
        private long serial;private final Map<String,Integer> depths=new HashMap<>();
        private Candidate create(List<String> children,List<String> source,List<Candidate> added){String id="candidate:"+(++serial);Candidate value=new Candidate(id,children,source);definitions.put(id,value);int depth=1;for(String child:children)depth=Math.max(depth,1+depths.get(child));depths.put(id,depth);added.add(value);return value;}
        private boolean contains(String parent,String child){if(parent.equals(child))return true;HashSet<String> visited=new HashSet<>();ArrayDeque<String> queue=new ArrayDeque<>();queue.add(parent);while(!queue.isEmpty()){String at=queue.removeFirst();if(!visited.add(at))continue;Candidate candidate=definitions.get(at);if(candidate==null)continue;for(String id:candidate.children){if(id.equals(child))return true;queue.add(id);}}return false;}
        Threading update(Graph graph,ExecutorService pool,int workers)throws Exception{
            int count=graph.wholes.size();int[] degree=new int[graph.identities.length];for(int endpoint:graph.endpoints)degree[endpoint]++;Map<String,String> owners=new HashMap<>(nodeOwner);ArrayList<Component> parts=new ArrayList<>(Collections.nCopies(count,null));ArrayList<Future<?>> jobs=new ArrayList<>();
            // A bounded number of data workers, not agents or one thread per candidate.
            for(int worker=0;worker<workers;worker++){final int lane=worker;jobs.add(pool.submit(()->{for(int i=lane;i<count;i+=workers)parts.set(i,component(graph,graph.wholes.get(i),owners,degree));}));}
            for(Future<?> job:jobs)job.get();
            HashMap<String,Integer> uses=new HashMap<>();for(Component part:parts){TreeSet<String> roots=new TreeSet<>(part.previous);for(String a:part.previous)for(String b:part.previous)if(!a.equals(b)&&contains(a,b))roots.remove(b);part.previous=roots;for(String id:roots)uses.merge(id,1,Integer::sum);}
            ArrayList<Candidate> added=new ArrayList<>();ArrayList<String> current=new ArrayList<>();int containers=0,maxDepth=0;
            for(int i=0;i<count;i++){Component part=parts.get(i);ArrayList<String> roots=new ArrayList<>();for(String id:part.previous){if(uses.get(id)>1)roots.add(create(Collections.emptyList(),Collections.singletonList(id),added).identity);else roots.add(id);}
                Candidate candidate;if(roots.isEmpty())candidate=create(Collections.emptyList(),Collections.emptyList(),added);else if(roots.size()==1)candidate=definitions.get(roots.get(0));else candidate=create(roots,Collections.emptyList(),added);
                for(int node:graph.wholes.get(i).nodes)nodeOwner.put(graph.identities[node],candidate.identity);
                current.add(candidate.identity);if(!candidate.children.isEmpty())containers++;maxDepth=Math.max(maxDepth,depths.get(candidate.identity));
            }
            TreeMap<String,List<Integer>> similar=new TreeMap<>();for(int i=0;i<count;i++)similar.computeIfAbsent(parts.get(i).signature,k->new ArrayList<>()).add(i);
            ArrayList<Population> populations=new ArrayList<>();for(Map.Entry<String,List<Integer>> group:similar.entrySet())if(group.getValue().size()>1)populations.add(population(group.getKey(),group.getValue(),parts,current));
            uncommitted.addAll(added);return new Threading(current,new ArrayList<>(uncommitted),populations,containers,maxDepth);
        }
    }
    private static final class Component {Set<String> previous=new TreeSet<>();String signature;double[] centre=new double[3];}
    private static Component component(Graph graph,Whole whole,Map<String,String> owners,int[] degree){
        Component result=new Component();for(int node:whole.nodes){String id=owners.get(graph.identities[node]);if(id!=null)result.previous.add(id);for(int axis=0;axis<3;axis++)result.centre[axis]+=graph.coordinates[node*3+axis]/whole.nodes.length;}
        int tips=0,junctions=0;for(int node:whole.nodes){int d=degree[node];if(d==1)tips++;else if(d>2)junctions++;}
        // A revisable coarse topology signature, not a semantic category or sameness proof.
        result.signature="topology/"+(int)(Math.log(Math.max(2,whole.nodes.length))/Math.log(2))+"/tips/"+(10*tips/whole.nodes.length)+"/junctions/"+(10*junctions/whole.nodes.length)+"/edgeRatio/"+(10*whole.edges/whole.nodes.length);
        return result;
    }
    private static Population population(String signature,List<Integer> members,List<Component> parts,List<String> current){
        double[] centre=new double[3];for(int i:members)for(int axis=0;axis<3;axis++)centre[axis]+=parts.get(i).centre[axis]/members.size();double[][] covariance=new double[3][3];for(int i:members)for(int a=0;a<3;a++)for(int b=0;b<3;b++)covariance[a][b]+=(parts.get(i).centre[a]-centre[a])*(parts.get(i).centre[b]-centre[b]);
        int largest=0;for(int i=1;i<3;i++)if(covariance[i][i]>covariance[largest][largest])largest=i;double[] axis=new double[3];axis[largest]=1;
        for(int turn=0;turn<24;turn++){double[] next=new double[3];double length=0;for(int a=0;a<3;a++){for(int b=0;b<3;b++)next[a]+=covariance[a][b]*axis[b];length+=next[a]*next[a];}if(length<1e-24)break;for(int a=0;a<3;a++)axis[a]=next[a]/Math.sqrt(length);}
        int sign=0;for(int a=1;a<3;a++)if(Math.abs(axis[a])>Math.abs(axis[sign]))sign=a;if(axis[sign]<0)for(int a=0;a<3;a++)axis[a]=-axis[a];
        HashMap<Integer,Double> projection=new HashMap<>();double transverse=0;for(int i:members){double along=0,total=0;for(int a=0;a<3;a++){double v=parts.get(i).centre[a]-centre[a];along+=v*axis[a];total+=v*v;}projection.put(i,along);transverse+=Math.max(0,total-along*along);}
        ArrayList<Integer> ordered=new ArrayList<>(members);ordered.sort(Comparator.<Integer>comparingDouble(projection::get).thenComparing(current::get));double gapSum=0,gapSquared=0;for(int i=1;i<ordered.size();i++){double gap=projection.get(ordered.get(i))-projection.get(ordered.get(i-1));gapSum+=gap;gapSquared+=gap*gap;}double mean=gapSum/(ordered.size()-1),variation=mean>1e-9?Math.sqrt(Math.max(0,gapSquared/(ordered.size()-1)-mean*mean))/mean:Double.NaN;double transverseRatio=mean>1e-9?Math.sqrt(transverse/ordered.size())/mean:Double.NaN;
        ArrayList<String> ids=new ArrayList<>();for(int i:ordered)ids.add(current.get(i));String pattern=ordered.size()>=3&&variation<.2&&transverseRatio<.2?"CANDIDATE_REGULAR_SPATIALLY_ORDERED_POPULATION":"CANDIDATE_SIMILAR_TOPOLOGY_POPULATION_ORDERED_ON_PRINCIPAL_AXIS";
        return new Population("population:"+hash(signature.getBytes(java.nio.charset.StandardCharsets.UTF_8)),pattern,ids,variation,transverseRatio);
    }
    /** Current-image boundary derivation. Every returned pair is an actual 8-neighbour
     * relation on a thinned difference ridge; absent observations never close a gap. */
    static final class Bounds {
        final float[] coordinates;final int high,low,ridges,omitted;final int[] components;
        Bounds(float[] xy,int hi,int lo,int n,int missing){this(xy,hi,lo,n,missing,new int[xy.length/4]);}
        Bounds(float[] xy,int hi,int lo,int n,int missing,int[] groups){coordinates=xy;high=hi;low=lo;ridges=n;omitted=missing;components=groups;}
    }
    static Bounds adjacencyBounds(short[] gx,short[] gy,int width,int height){
        int size=Math.multiplyExact(width,height);if(width<3||height<3||gx.length<size||gy.length<size)return new Bounds(new float[0],24,12,0,0);
        int[] magnitude=new int[size],histogram=new int[512];
        for(int i=0;i<size;i++){int power=(int)Math.hypot(gx[i],gy[i]);magnitude[i]=power;histogram[Math.min(511,power)]++;}
        int median=0,seen=0;while(median<511&&(seen+=histogram[median])<size/2)median++;
        int high=Math.max(24,median*2),low=Math.max(12,high/2);boolean[] ridge=new boolean[size],admitted=new boolean[size];int[] queue=new int[size];int tail=0;
        for(int y=1;y<height-1;y++)for(int x=1;x<width-1;x++){
            int at=y*width+x,power=magnitude[at];if(power<low)continue;
            int ax=Math.abs(gx[at]),ay=Math.abs(gy[at]),offset;
            if(ay*1000<ax*414)offset=1;else if(ay*414>ax*1000)offset=width;else offset=(gx[at]*gy[at]>=0)?width+1:width-1;
            // One side is strict: a two-pixel plateau must not become two boundaries.
            if(power<=magnitude[at-offset]||power<magnitude[at+offset])continue;
            ridge[at]=true;if(power>=high){admitted[at]=true;queue[tail++]=at;}
        }
        for(int head=0;head<tail;head++){int at=queue[head],x=at%width,y=at/width;for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){
            if(dx==0&&dy==0)continue;int xx=x+dx,yy=y+dy;if(xx<1||xx>=width-1||yy<1||yy>=height-1)continue;
            int other=yy*width+xx;if(ridge[other]&&!admitted[other]){admitted[other]=true;queue[tail++]=other;}
        }}
        for(int i=0;i<size;i++)queue[i]=i;
        float[] result=new float[Math.max(16,tail*2)*4];int count=0,omitted=0;
        for(int y=1;y<height-1;y++)for(int x=1;x<width-1;x++){int at=y*width+x;if(!admitted[at])continue;
            for(int dy=0;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){
                if(dy==0&&dx<=0)continue;int xx=x+dx,yy=y+dy;if(xx<1||xx>=width-1||yy>=height-1)continue;int other=yy*width+xx;if(!admitted[other])continue;
                // Diagonal adjacency is retained only when it is not a shortcut across
                // already observed orthogonal neighbours.
                if(dx!=0&&dy!=0&&(admitted[at+dx]||admitted[at+dy*width]))continue;
                double agreement=(double)gx[at]*gx[other]+(double)gy[at]*gy[other];
                if(agreement<.35*magnitude[at]*magnitude[other])continue;
                if(Math.abs(gx[at]*dx+gy[at]*dy)>.9*magnitude[at]*Math.hypot(dx,dy))continue;
                if(count+4>result.length)result=Arrays.copyOf(result,Math.max(count+4,Math.multiplyExact(result.length,2)));
                int firstRoot=root(queue,at),secondRoot=root(queue,other);if(firstRoot!=secondRoot)queue[secondRoot]=firstRoot;
                result[count++]=x;result[count++]=y;result[count++]=xx;result[count++]=yy;
            }
        }
        int[] components=new int[count/4];for(int i=0;i<count;i+=4)components[i/4]=root(queue,(int)result[i+1]*width+(int)result[i]);
        return new Bounds(Arrays.copyOf(result,count),high,low,tail,omitted,components);
    }
    static final class Whole {
        final String identity;final int[] nodes;final int edges;
        Whole(String key,int[] members,int count){identity=key;nodes=members;edges=count;}
    }
    static final class Graph {
        final int[] degree;final String[] identities;final float[] coordinates;final int[] endpoints;final List<Whole> wholes;final int unresolvedEdges;final String identity;
        Graph(String[] ids,float[] xyz,int[] edges,List<Whole> components,int missing,String key){identities=ids;coordinates=xyz;endpoints=edges;degree=new int[ids.length];for(int at=0;at<edges.length;at++)degree[edges[at]]++;wholes=components;unresolvedEdges=missing;identity=key;}
        double length(int a,int b){double x=coordinates[a*3]-coordinates[b*3],y=coordinates[a*3+1]-coordinates[b*3+1],z=coordinates[a*3+2]-coordinates[b*3+2];return Math.sqrt(x*x+y*y+z*z);}
        double angleDegrees(int a,int vertex,int b){double dot=0,aa=0,bb=0;for(int axis=0;axis<3;axis++){double u=coordinates[a*3+axis]-coordinates[vertex*3+axis],v=coordinates[b*3+axis]-coordinates[vertex*3+axis];dot+=u*v;aa+=u*u;bb+=v*v;}if(aa==0||bb==0)return Double.NaN;return Math.toDegrees(Math.acos(Math.max(-1,Math.min(1,dot/Math.sqrt(aa*bb)))));}
        boolean closedBoundary(Whole whole){if(whole.nodes.length<3||whole.edges!=whole.nodes.length)return false;for(int node:whole.nodes)if(degree[node]!=2)return false;int first=whole.nodes[0],second=whole.nodes[1];double ux=coordinates[second*3]-coordinates[first*3],uy=coordinates[second*3+1]-coordinates[first*3+1],uz=coordinates[second*3+2]-coordinates[first*3+2];for(int node:whole.nodes){double vx=coordinates[node*3]-coordinates[first*3],vy=coordinates[node*3+1]-coordinates[first*3+1],vz=coordinates[node*3+2]-coordinates[first*3+2];if(Math.hypot(uy*vz-uz*vy,Math.hypot(uz*vx-ux*vz,ux*vy-uy*vx))>0)return true;}return false;}
        int cycleRank(Whole whole){return Math.max(0,whole.edges-whole.nodes.length+1);}
        byte[] binary(){ByteBuffer buffer=ByteBuffer.allocate(12+coordinates.length*4+endpoints.length*4).order(ByteOrder.LITTLE_ENDIAN);buffer.putInt(1).putInt(identities.length).putInt(endpoints.length/2);for(float value:coordinates)buffer.putFloat(value);for(int value:endpoints)buffer.putInt(value);return buffer.array();}
        byte[] chunkBinary(float[] footprint,long[] referenceEpoch){if(footprint.length!=identities.length||referenceEpoch.length!=identities.length)throw new IllegalArgumentException("Chunk operands do not cover graph identities");ByteBuffer buffer=ByteBuffer.allocate(12+identities.length*24+endpoints.length*4).order(ByteOrder.LITTLE_ENDIAN);buffer.putInt(2).putInt(identities.length).putInt(endpoints.length/2);for(int node=0;node<identities.length;node++){for(int axis=0;axis<3;axis++)buffer.putFloat(coordinates[node*3+axis]);buffer.putFloat(footprint[node]).putLong(referenceEpoch[node]);}for(int value:endpoints)buffer.putInt(value);return buffer.array();}
        byte[] chunkBinary(float[] footprint,long[] epoch,int[] reference,float[] nativeXYZ){if(footprint.length!=identities.length||epoch.length!=identities.length||reference.length!=identities.length||nativeXYZ.length!=coordinates.length)throw new IllegalArgumentException("Reference operands do not cover chunks");ByteBuffer out=ByteBuffer.allocate(12+identities.length*28+endpoints.length*4).order(ByteOrder.LITTLE_ENDIAN);out.putInt(3).putInt(identities.length).putInt(endpoints.length/2);for(int n=0;n<identities.length;n++){for(int a=0;a<3;a++)out.putFloat(nativeXYZ[n*3+a]);out.putFloat(footprint[n]).putLong(epoch[n]).putInt(reference[n]);}for(int endpoint:endpoints)out.putInt(endpoint);return out.array();}
    }
    private static int root(int[] parent,int node){while(parent[node]!=node){parent[node]=parent[parent[node]];node=parent[node];}return node;}
    private static String hash(byte[] value){try{byte[] digest=MessageDigest.getInstance("SHA-256").digest(value);StringBuilder text=new StringBuilder();for(byte b:digest)text.append(String.format(Locale.ROOT,"%02x",b&255));return text.toString();}catch(Exception e){throw new IllegalStateException(e);}}
    static String chunkIdentity(byte[] value){return hash(value);}
    static Graph form(Map<String,float[]> input,Set<String> links){ArrayList<String> valid=new ArrayList<>();for(Map.Entry<String,float[]> entry:input.entrySet()){float[] point=entry.getValue();if(point!=null&&point.length==3&&Float.isFinite(point[0])&&Float.isFinite(point[1])&&Float.isFinite(point[2]))valid.add(entry.getKey());}Collections.sort(valid);String[] ids=valid.toArray(new String[0]);HashMap<String,Integer> index=new HashMap<>();float[] xyz=new float[ids.length*3];int[] parent=new int[ids.length];for(int i=0;i<ids.length;i++){index.put(ids[i],i);parent[i]=i;System.arraycopy(input.get(ids[i]),0,xyz,i*3,3);}ArrayList<String> ordered=new ArrayList<>(links);Collections.sort(ordered);int[] edges=new int[ordered.size()*2];int count=0,missing=0;for(String link:ordered){int cut=link.indexOf('|');if(cut<0){missing++;continue;}Integer a=index.get(link.substring(0,cut)),b=index.get(link.substring(cut+1));if(a==null||b==null||a.equals(b)){missing++;continue;}edges[count++]=a;edges[count++]=b;int ra=root(parent,a),rb=root(parent,b);if(ra!=rb)parent[Math.max(ra,rb)]=Math.min(ra,rb);}edges=Arrays.copyOf(edges,count);TreeMap<Integer,ArrayList<Integer>> components=new TreeMap<>();for(int i=0;i<ids.length;i++)components.computeIfAbsent(root(parent,i),ignored->new ArrayList<>()).add(i);HashMap<Integer,Integer> edgeCounts=new HashMap<>();for(int i=0;i<count;i+=2){int r=root(parent,edges[i]);edgeCounts.put(r,edgeCounts.getOrDefault(r,0)+1);}ArrayList<Whole> wholes=new ArrayList<>();for(Map.Entry<Integer,ArrayList<Integer>> component:components.entrySet()){int n=edgeCounts.getOrDefault(component.getKey(),0);if(n==0)continue;int[] members=new int[component.getValue().size()];StringBuilder names=new StringBuilder();for(int i=0;i<members.length;i++){members[i]=component.getValue().get(i);names.append(ids[members[i]]).append('\n');}wholes.add(new Whole(hash(names.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)),members,n));}Graph temporary=new Graph(ids,xyz,edges,wholes,missing,"");MessageDigest digest;try{digest=MessageDigest.getInstance("SHA-256");digest.update(String.join("\n",ids).getBytes(java.nio.charset.StandardCharsets.UTF_8));digest.update(temporary.binary());}catch(Exception e){throw new IllegalStateException(e);}return new Graph(ids,xyz,edges,wholes,missing,hash(digest.digest()));}
}
