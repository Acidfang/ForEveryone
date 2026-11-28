package nz.joe.fractureinventory;

/** Revisable presence evidence. Missing coverage and occlusion never mean disappearance. */
final class PresenceFilter {
    enum State { UNCHECKED, REOBSERVED, UNOBSERVED, OUT_OF_VIEW, OCCLUDED, CONTRADICTED }
    static final long RECHECK_AGE_NS=15_000_000_000L;
    static State compare(double expectedMetres,double observedMetres,int confidence,boolean inView){if(!inView)return State.OUT_OF_VIEW;if(!Double.isFinite(expectedMetres)||expectedMetres<=0||!Double.isFinite(observedMetres)||observedMetres<=0||confidence<128)return State.UNOBSERVED;double tolerance=Math.max(.03,.03*expectedMetres);if(Math.abs(expectedMetres-observedMetres)<=tolerance)return State.REOBSERVED;return observedMetres<expectedMetres?State.OCCLUDED:State.CONTRADICTED;}
    long lastObservedNs,lastCheckedNs;int contradictions,reobservations;State state=State.UNCHECKED;
    void observed(long moment){lastObservedNs=Math.max(lastObservedNs,moment);}
    boolean check(long sourceMoment,State next){if(sourceMoment<=lastCheckedNs)return false;lastCheckedNs=sourceMoment;boolean changed=state!=next;int priorContradictions=contradictions;state=next;if(next==State.REOBSERVED){reobservations++;contradictions=0;observed(sourceMoment);}else {reobservations=0;if(next==State.CONTRADICTED)contradictions=Math.min(3,contradictions+1);}return changed||contradictions!=priorContradictions;}
    boolean matched(long moment){return state==State.REOBSERVED&&reobservations>=3&&moment>=lastObservedNs&&moment-lastObservedNs<=RECHECK_AGE_NS;}
    boolean drawable(long currentMoment){return currentMoment>=lastObservedNs&&contradictions<3;}
    float opacity(long moment){return state==State.OCCLUDED||state==State.OUT_OF_VIEW||state==State.UNOBSERVED||moment-lastObservedNs>RECHECK_AGE_NS?.18f:state==State.REOBSERVED?.85f:.35f;}
    String status(long currentMoment){if(contradictions>=3)return "CHALLENGED_BY_REPEATED_VISIBLE_DEPTH";if(currentMoment-lastObservedNs>RECHECK_AGE_NS)return "NEEDS_RECHECK";return state.name();}
}
