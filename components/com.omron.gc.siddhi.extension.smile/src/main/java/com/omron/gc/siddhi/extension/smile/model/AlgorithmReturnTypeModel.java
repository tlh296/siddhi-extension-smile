package com.omron.gc.siddhi.extension.smile.model;

import java.io.Serializable;

public class AlgorithmReturnTypeModel implements Serializable{

    private long id;
    private String name;
    private String className;

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    @Override
    public String toString() {
        return "AlgorithmReturnTypeModel{" + super.toString() +
                ", id = " + id +
                ", name = " + name +
                ", className = " + className +
                '}';
    }
}
