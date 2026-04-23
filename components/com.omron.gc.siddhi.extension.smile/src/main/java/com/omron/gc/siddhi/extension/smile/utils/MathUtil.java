package com.omron.gc.siddhi.extension.smile.utils;

import java.util.LinkedList;

public class MathUtil {

    public static int[] linkedList2IntArray(LinkedList<Object> data){
        int[] ints = data.stream().mapToInt(i -> Integer.valueOf(i.toString())).toArray();
        return ints;
    }

    public static double[] linkedList2DoubleArray(LinkedList<Object> data) {
        double[] doubles = data.stream().mapToDouble(i -> Double.valueOf(i.toString())).toArray();
        return doubles;
    }

    public static LinkedList<Double> array2LinkedList(double[] data){
        LinkedList<Double> linkedList= new LinkedList<>();
        for (double dataDatum : data) {
            linkedList.add(dataDatum);
        }
        return linkedList;
    }

    public static LinkedList<Integer> array2LinkedList(int[] data){
        LinkedList<Integer> linkedList= new LinkedList<>();
        for (int dataDatum : data) {
            linkedList.add(dataDatum);
        }
        return linkedList;
    }

}
