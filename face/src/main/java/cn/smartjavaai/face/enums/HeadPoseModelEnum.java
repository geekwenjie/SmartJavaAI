package cn.smartjavaai.face.enums;

/**
 * 人脸姿态检测模型枚举
 * @author hyw
 * @date 2026/8/25
 */
public enum HeadPoseModelEnum {

    SEETA_FACE6_MODEL("SeetaFace6Model"),

    SIX_DREP_NET_MODEL("SixDRepNetModel");

    private final String modelClassName;

    HeadPoseModelEnum(String modelClassName) {
        this.modelClassName = modelClassName;
    }

    public String getModelClassName() {
        return modelClassName;
    }

    /**
     * 根据名称获取枚举 (忽略大小写和下划线变体)
     */
    public static HeadPoseModelEnum fromName(String name) {
        String formatted = name.trim().toUpperCase().replaceAll("[-_]", "");
        for (HeadPoseModelEnum model : values()) {
            if (model.name().replaceAll("_", "").equals(formatted)) {
                return model;
            }
        }
        throw new IllegalArgumentException("未知模型名称: " + name);
    }

}
