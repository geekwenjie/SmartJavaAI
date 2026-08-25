package cn.smartjavaai.face.config;

import cn.smartjavaai.common.config.ModelConfig;
import cn.smartjavaai.face.enums.HeadPoseModelEnum;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 人脸姿态检测模型配置
 * @author hyw
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class HeadPoseConfig extends ModelConfig {

    /**
     * 人脸姿态检测模型枚举
     */
    private HeadPoseModelEnum modelEnum = HeadPoseModelEnum.SEETA_FACE6_MODEL;

    /**
     * 模型路径
     * SeetaFace6: 模型目录路径（包含 pose_estimation.csta）
     * SixDRepNet: ONNX 模型文件路径（如 6drepnet.onnx）
     */
    private String modelPath;


    public HeadPoseConfig() {
    }

    public HeadPoseConfig(HeadPoseModelEnum modelEnum) {
        this.modelEnum = modelEnum;
    }

    public HeadPoseConfig(HeadPoseModelEnum modelEnum, String modelPath) {
        this.modelEnum = modelEnum;
        this.modelPath = modelPath;
    }

    public HeadPoseConfig(String modelPath) {
        this.modelPath = modelPath;
    }

}
