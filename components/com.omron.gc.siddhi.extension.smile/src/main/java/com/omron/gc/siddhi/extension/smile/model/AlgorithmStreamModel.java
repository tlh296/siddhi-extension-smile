package com.omron.gc.siddhi.extension.smile.model;

import java.io.Serializable;

public class AlgorithmStreamModel implements Serializable {

    private long id;
    private String name;
    private AlgorithmStreamFieldModel[] streamField;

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

    public AlgorithmStreamFieldModel[] getStreamField() {
        return streamField;
    }

    public void setStreamField(AlgorithmStreamFieldModel[] streamField) {
        this.streamField = streamField;
    }

    @Override
    public String toString() {
        return "AlgorithmStreamModel{" + super.toString() +
                ", id = " + id +
                ", name = " + name +
                ", streamField = " + streamField +
                '}';
    }
}
