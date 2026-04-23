package com.omron.gc.siddhi.extension.smile.model;

import java.io.Serializable;

public class AlgorithmStreamFieldModel implements Serializable{

    private Long id;
    private String name ;
    private String type;
    private int index;
    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public int getIndex() {
        return index;
    }

    public void setIndex(int index) {
        this.index = index;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    @Override
    public String toString() {
        return "AlgorithmStreamFieldModel{" + super.toString() +
                ", id = " + id +
                ", name = " + name +
                ", type = " + type +
                ", index = " + index +
                '}';
    }
}
