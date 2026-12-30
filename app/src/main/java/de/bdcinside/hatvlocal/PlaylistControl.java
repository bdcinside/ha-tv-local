package de.bdcinside.hatvlocal;

import java.util.List;

/** A temporary pause is independent of manual navigation and the stored rotation choice. */
final class PlaylistControl {
    private boolean paused;
    void reset(){paused=false;}
    boolean isPaused(){return paused;}
    void setPaused(boolean value){paused=value;}
    boolean mayRotate(boolean configured,int count){return configured&&!paused&&count>1;}
    static String adjacent(List<String> active,String current,int direction){
        if(active.size()<2)return null;
        int index=active.indexOf(current);
        if(index<0)return direction<0?active.get(active.size()-1):active.get(0);
        return active.get(Math.floorMod(index+(direction<0?-1:1),active.size()));
    }
}
