package tv.luma;

import java.text.Normalizer;
import java.util.*;
import static tv.luma.Models.*;

/** Search the current player lineup without changing its stable one-based numbers. */
final class ChannelIndex {
    private final List<Title> all;
    private final String[] names;
    private String[] schedule;
    private long minute=-1;
    ChannelIndex(List<Title> all){
        this.all=all;
        names=new String[all.size()];
        for(int n=0;n<all.size();n++)names[n]=fold(all.get(n).name);
    }
    private static String fold(String s){
        return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).trim();
    }
    List<Integer> search(String input,long now){
        String query=fold(input);
        List<Integer> matches=new ArrayList<>(),programmes=new ArrayList<>();
        boolean numeric=query.matches("[0-9]+");
        if(!query.isEmpty()&&!numeric&&(schedule==null||minute!=now/60000)){
            schedule=new String[all.size()];
            minute=now/60000;
            for(int n=0;n<all.size();n++){
                Programme p=Programme.read(all.get(n).json,now);
                schedule[n]=fold(p.now+" "+p.next);
            }
        }
        for(int n=0;n<all.size();n++){
            String number=Integer.toString(n+1);
            if(numeric&&number.equals(query))matches.add(0,n);
            else if(names[n].contains(query)||numeric&&number.startsWith(query))matches.add(n);
            else if(!numeric&&!query.isEmpty()&&schedule[n].contains(query))programmes.add(n);
        }
        matches.addAll(programmes);
        return matches;
    }
    List<Integer> recent(List<String> ids){
        Map<String,Integer> byId=new HashMap<>();
        for(int i=0;i<all.size();i++)byId.put(LiveGuide.id(all.get(i)),i);
        List<Integer> result=new ArrayList<>();
        for(String id:ids){
            Integer index=byId.get(id);
            if(index!=null&&!result.contains(index))result.add(index);
        }
        return result;
    }
}
