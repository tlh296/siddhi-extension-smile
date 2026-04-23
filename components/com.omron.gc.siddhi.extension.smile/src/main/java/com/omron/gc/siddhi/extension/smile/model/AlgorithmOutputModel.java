package com.omron.gc.siddhi.extension.smile.model;

import java.io.Serializable;

public class AlgorithmOutputModel implements Serializable{

    private long id;
    private String name;
    private String type;
    private int index;
    private int resultIndex;
    private String convertType;

    /**
     * @return the convertType
     */
    public String getConvertType() {
        return convertType;
    }

    /**
     * @param convertType the convertType to set
     */
    public void setConvertType(String convertType) {
        this.convertType = convertType;
    }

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

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public int getIndex() {
        return index;
    }

    public int getResultIndex() {
        return resultIndex;
    }

    public void setResultIndex(int resultIndex) {
        this.resultIndex = resultIndex;
    }

    public void setIndex(int index) {
        this.index = index;
    }
    @Override
    public String toString() {
        return String.format("AlgorithmOutputModel [id=%s, name=%s, type=%s, index=%s, resultIndex=%s, convertType=%s]",
                id, name, type, index, resultIndex, convertType);
    }
}
