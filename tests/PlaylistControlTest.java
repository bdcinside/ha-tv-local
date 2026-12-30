package de.bdcinside.hatvlocal;
import java.util.List;

public final class PlaylistControlTest {
    private static void require(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        var control=new PlaylistControl();
        var active=List.of("/a","/b","/c");
        require(control.mayRotate(true,3));
        control.setPaused(true);
        require(!control.mayRotate(true,3));
        require(PlaylistControl.adjacent(active,"/b",1).equals("/c"));
        require(PlaylistControl.adjacent(active,"/a",-1).equals("/c"));
        require(PlaylistControl.adjacent(active,"/c",1).equals("/a"));
        require(PlaylistControl.adjacent(active,"/other",-1).equals("/c"));
        require(PlaylistControl.adjacent(active,"/other",1).equals("/a"));
        control.setPaused(false);
        require(control.mayRotate(true,3));
        require(!control.mayRotate(false,3));
        require(!control.mayRotate(true,1));
        require(PlaylistControl.adjacent(List.of("/a"),"/a",1)==null);
        control.setPaused(true);control.reset();require(!control.isPaused());
        System.out.println("PASS: pause preserves manual navigation; ordered wrapping and rotation configuration.");
    }
}
