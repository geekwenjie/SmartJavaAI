package cn.smartjavaai.face.model.headpose;

import ai.djl.modality.cv.Image;
import cn.smartjavaai.common.entity.DetectionRectangle;
import cn.smartjavaai.common.entity.DetectionResponse;
import cn.smartjavaai.common.entity.face.HeadPose;
import cn.smartjavaai.face.config.HeadPoseConfig;

import java.awt.image.BufferedImage;
import java.util.List;

/**
 * 人脸姿态检测模型接口
 * <p>
 * 支持多种后端实现（SeetaFace6、SixDRepNet等），检测人脸的 pitch/yaw/roll 三个欧拉角。
 * </p>
 *
 * @author hyw
 */
public interface HeadPoseModel extends AutoCloseable {

    /**
     * 加载模型
     * @param config 模型配置
     */
    void loadModel(HeadPoseConfig config);

    /**
     * 单人脸姿态检测（基于人脸框）
     * @param image 原始图片 BufferedImage
     * @param faceDetectionRectangle 人脸检测结果-人脸框
     * @return 姿态结果（pitch/yaw/roll，单位：度）
     */
    default HeadPose predict(BufferedImage image, DetectionRectangle faceDetectionRectangle) {
        throw new UnsupportedOperationException("默认不支持该功能");
    }

    /**
     * 单人脸姿态检测（基于人脸框）
     * @param imagePath 图片路径
     * @param faceDetectionRectangle 人脸检测结果-人脸框
     * @return 姿态结果
     */
    default HeadPose predict(String imagePath, DetectionRectangle faceDetectionRectangle) {
        throw new UnsupportedOperationException("默认不支持该功能");
    }

    /**
     * 单人脸姿态检测（基于人脸框）
     * @param imageData 图片字节流
     * @param faceDetectionRectangle 人脸检测结果-人脸框
     * @return 姿态结果
     */
    default HeadPose predict(byte[] imageData, DetectionRectangle faceDetectionRectangle) {
        throw new UnsupportedOperationException("默认不支持该功能");
    }

    /**
     * 单人脸姿态检测（裁剪后的人脸）
     * @param croppedFace 已裁剪的人脸图片 BufferedImage
     * @return 姿态结果
     */
    default HeadPose predictCropedFace(BufferedImage croppedFace) {
        throw new UnsupportedOperationException("默认不支持该功能");
    }

    /**
     * 单人脸姿态检测（裁剪后的人脸）
     * @param imagePath 已裁剪的人脸图片路径
     * @return 姿态结果
     */
    default HeadPose predictCropedFace(String imagePath) {
        throw new UnsupportedOperationException("默认不支持该功能");
    }

    /**
     * 单人脸姿态检测（裁剪后的人脸）
     * @param imageData 已裁剪的人脸图片字节流
     * @return 姿态结果
     */
    default HeadPose predictCropedFace(byte[] imageData) {
        throw new UnsupportedOperationException("默认不支持该功能");
    }

    /**
     * 多人脸姿态检测（基于已检测结果）
     * @param image 原始图片 BufferedImage
     * @param faceDetectionResponse 人脸检测结果
     * @return 每张人脸的姿态结果列表
     */
    default List<HeadPose> predict(BufferedImage image, DetectionResponse faceDetectionResponse) {
        throw new UnsupportedOperationException("默认不支持该功能");
    }

    /**
     * 多人脸姿态检测（基于已检测结果）
     * @param imagePath 图片路径
     * @param faceDetectionResponse 人脸检测结果
     * @return 每张人脸的姿态结果列表
     */
    default List<HeadPose> predict(String imagePath, DetectionResponse faceDetectionResponse) {
        throw new UnsupportedOperationException("默认不支持该功能");
    }

    /**
     * 多人脸姿态检测（基于已检测结果）
     * @param imageData 图片字节流
     * @param faceDetectionResponse 人脸检测结果
     * @return 每张人脸的姿态结果列表
     */
    default List<HeadPose> predict(byte[] imageData, DetectionResponse faceDetectionResponse) {
        throw new UnsupportedOperationException("默认不支持该功能");
    }

    // ==================== DJL Image 变体 ====================

    /**
     * 单人脸姿态检测（基于人脸框）- DJL Image
     * @param image DJL Image
     * @param faceDetectionRectangle 人脸检测结果-人脸框
     * @return 姿态结果
     */
    default HeadPose predict(Image image, DetectionRectangle faceDetectionRectangle) {
        throw new UnsupportedOperationException("默认不支持该功能");
    }

    /**
     * 单人脸姿态检测（裁剪后的人脸）- DJL Image
     * @param croppedFace 已裁剪的人脸 DJL Image
     * @return 姿态结果
     */
    default HeadPose predictCropedFace(Image croppedFace) {
        throw new UnsupportedOperationException("默认不支持该功能");
    }

    /**
     * 多人脸姿态检测（基于已检测结果）- DJL Image
     * @param image DJL Image
     * @param faceDetectionResponse 人脸检测结果
     * @return 每张人脸的姿态结果列表
     */
    default List<HeadPose> predict(Image image, DetectionResponse faceDetectionResponse) {
        throw new UnsupportedOperationException("默认不支持该功能");
    }

    /**
     * 设置是否由工厂管理
     * @param fromFactory true 表示由工厂创建
     */
    default void setFromFactory(boolean fromFactory) {
        throw new UnsupportedOperationException("默认不支持该功能");
    }

}
