package cn.smartjavaai.face.model.headpose;

import ai.djl.modality.cv.Image;
import cn.smartjavaai.common.entity.DetectionInfo;
import cn.smartjavaai.common.entity.DetectionRectangle;
import cn.smartjavaai.common.entity.DetectionResponse;
import cn.smartjavaai.common.entity.face.HeadPose;
import cn.smartjavaai.common.enums.DeviceEnum;
import cn.smartjavaai.common.utils.BufferedImageUtils;
import cn.smartjavaai.common.utils.FileUtils;
import cn.smartjavaai.common.utils.ImageUtils;
import cn.smartjavaai.common.utils.PoolUtils;
import cn.smartjavaai.face.config.HeadPoseConfig;
import cn.smartjavaai.face.exception.FaceException;
import cn.smartjavaai.face.factory.HeadPoseModelFactory;
import cn.smartjavaai.face.seetaface.NativeLoader;
import cn.smartjavaai.face.utils.Seetaface6Utils;
import com.seeta.pool.PoseEstimatorPool;
import com.seeta.pool.SeetaConfSetting;
import com.seeta.sdk.*;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * SeetaFace6 人脸姿态检测模型
 * <p>
 * 基于 SeetaFace6 的 PoseEstimator 实现人脸姿态（pitch/yaw/roll）检测。
 * </p>
 *
 * @author hyw
 * @date 2026/8/25
 */
@Slf4j
public class Seetaface6HeadPoseModel implements HeadPoseModel {

    private PoseEstimatorPool poseEstimatorPool;

    private HeadPoseConfig config;

    private boolean fromFactory = false;

    @Override
    public void loadModel(HeadPoseConfig config) {
        if (StringUtils.isBlank(config.getModelPath())) {
            throw new FaceException("modelPath is null");
        }
        this.config = config;
        // 加载 SeetaFace6 依赖库
        NativeLoader.loadNativeLibraries(config.getDevice());
        log.debug("Loading seetaFace6 library successfully.");

        String[] poseEstimatorModelPath = {config.getModelPath() + File.separator + "pose_estimation.csta"};
        SeetaDevice device = SeetaDevice.SEETA_DEVICE_AUTO;
        int gpuId = 0;
        if (Objects.nonNull(config.getDevice())) {
            device = config.getDevice() == DeviceEnum.CPU ? SeetaDevice.SEETA_DEVICE_CPU : SeetaDevice.SEETA_DEVICE_GPU;
            if (config.getGpuId() >= 0 && device == SeetaDevice.SEETA_DEVICE_GPU) {
                gpuId = config.getGpuId();
            }
        }

        try {
            SeetaModelSetting poseEstimatorPoolSetting = new SeetaModelSetting(gpuId, poseEstimatorModelPath, device);
            SeetaConfSetting poseEstimatorPoolConfSetting = new SeetaConfSetting(poseEstimatorPoolSetting);
            this.poseEstimatorPool = new PoseEstimatorPool(poseEstimatorPoolConfSetting);

            int predictorPoolSize = config.getPredictorPoolSize();
            if (predictorPoolSize <= 0) {
                predictorPoolSize = Runtime.getRuntime().availableProcessors();
            }
            poseEstimatorPool.setMaxTotal(predictorPoolSize);
            log.debug("SeetaFace6 HeadPose 模型推理器线程池最大数量: {}", predictorPoolSize);
        } catch (FileNotFoundException e) {
            throw new FaceException(e);
        }
    }

    @Override
    public HeadPose predict(BufferedImage image, DetectionRectangle faceDetectionRectangle) {
        if (!BufferedImageUtils.isImageValid(image)) {
            throw new FaceException("图像无效");
        }
        if (Objects.isNull(faceDetectionRectangle)) {
            throw new FaceException("无人脸数据");
        }
        PoseEstimator poseEstimator = null;
        try {
            poseEstimator = poseEstimatorPool.borrowObject();
            SeetaImageData imageData = new SeetaImageData(image.getWidth(), image.getHeight(), 3);
            imageData.data = BufferedImageUtils.getMatrixBGR(image);
            SeetaRect seetaRect = Seetaface6Utils.convertToSeetaRect(faceDetectionRectangle);
            return estimatePose(poseEstimator, imageData, seetaRect);
        } catch (Exception e) {
            throw new FaceException("人脸姿态检测错误", e);
        } finally {
            PoolUtils.returnToPool(poseEstimatorPool, poseEstimator);
        }
    }

    @Override
    public HeadPose predict(String imagePath, DetectionRectangle faceDetectionRectangle) {
        if (!FileUtils.isFileExists(imagePath)) {
            throw new FaceException("图像文件不存在");
        }
        BufferedImage image;
        try {
            image = ImageIO.read(new File(Paths.get(imagePath).toAbsolutePath().toString()));
        } catch (IOException e) {
            throw new FaceException("无效图片路径", e);
        }
        return predict(image, faceDetectionRectangle);
    }

    @Override
    public HeadPose predict(byte[] imageData, DetectionRectangle faceDetectionRectangle) {
        if (Objects.isNull(imageData)) {
            throw new FaceException("图像无效");
        }
        try {
            return predict(ImageIO.read(new ByteArrayInputStream(imageData)), faceDetectionRectangle);
        } catch (IOException e) {
            throw new FaceException("错误的图像", e);
        }
    }

    @Override
    public HeadPose predictCropedFace(BufferedImage croppedFace) {
        if (!BufferedImageUtils.isImageValid(croppedFace)) {
            throw new FaceException("图像无效");
        }
        PoseEstimator poseEstimator = null;
        try {
            poseEstimator = poseEstimatorPool.borrowObject();
            SeetaImageData imageData = new SeetaImageData(croppedFace.getWidth(), croppedFace.getHeight(), 3);
            imageData.data = BufferedImageUtils.getMatrixBGR(croppedFace);
            // 裁剪后的人脸使用全图区域作为人脸框
            SeetaRect seetaRect = new SeetaRect();
            seetaRect.x = 0;
            seetaRect.y = 0;
            seetaRect.width = croppedFace.getWidth();
            seetaRect.height = croppedFace.getHeight();
            return estimatePose(poseEstimator, imageData, seetaRect);
        } catch (Exception e) {
            throw new FaceException("人脸姿态检测错误", e);
        } finally {
            PoolUtils.returnToPool(poseEstimatorPool, poseEstimator);
        }
    }

    @Override
    public HeadPose predictCropedFace(String imagePath) {
        if (!FileUtils.isFileExists(imagePath)) {
            throw new FaceException("图像文件不存在");
        }
        BufferedImage image;
        try {
            image = ImageIO.read(new File(Paths.get(imagePath).toAbsolutePath().toString()));
        } catch (IOException e) {
            throw new FaceException("无效图片路径", e);
        }
        return predictCropedFace(image);
    }

    @Override
    public HeadPose predictCropedFace(byte[] imageData) {
        if (Objects.isNull(imageData)) {
            throw new FaceException("图像无效");
        }
        try {
            return predictCropedFace(ImageIO.read(new ByteArrayInputStream(imageData)));
        } catch (IOException e) {
            throw new FaceException("错误的图像", e);
        }
    }

    @Override
    public List<HeadPose> predict(BufferedImage image, DetectionResponse faceDetectionResponse) {
        if (!BufferedImageUtils.isImageValid(image)) {
            throw new FaceException("图像无效");
        }
        if (Objects.isNull(faceDetectionResponse) || Objects.isNull(faceDetectionResponse.getDetectionInfoList()) || faceDetectionResponse.getDetectionInfoList().isEmpty()) {
            throw new FaceException("无人脸数据");
        }
        PoseEstimator poseEstimator = null;
        List<HeadPose> headPoseList = new ArrayList<>();
        try {
            poseEstimator = poseEstimatorPool.borrowObject();
            for (DetectionInfo detectionInfo : faceDetectionResponse.getDetectionInfoList()) {
                SeetaImageData imageData = new SeetaImageData(image.getWidth(), image.getHeight(), 3);
                imageData.data = BufferedImageUtils.getMatrixBGR(image);
                SeetaRect seetaRect = Seetaface6Utils.convertToSeetaRect(detectionInfo.getDetectionRectangle());
                HeadPose headPose = estimatePose(poseEstimator, imageData, seetaRect);
                headPoseList.add(headPose);
            }
        } catch (Exception e) {
            throw new FaceException("人脸姿态检测错误", e);
        } finally {
            PoolUtils.returnToPool(poseEstimatorPool, poseEstimator);
        }
        return headPoseList;
    }

    @Override
    public List<HeadPose> predict(String imagePath, DetectionResponse faceDetectionResponse) {
        if (!FileUtils.isFileExists(imagePath)) {
            throw new FaceException("图像文件不存在");
        }
        BufferedImage image;
        try {
            image = ImageIO.read(new File(Paths.get(imagePath).toAbsolutePath().toString()));
        } catch (IOException e) {
            throw new FaceException("无效图片路径", e);
        }
        return predict(image, faceDetectionResponse);
    }

    @Override
    public List<HeadPose> predict(byte[] imageData, DetectionResponse faceDetectionResponse) {
        if (Objects.isNull(imageData)) {
            throw new FaceException("图像无效");
        }
        try {
            return predict(ImageIO.read(new ByteArrayInputStream(imageData)), faceDetectionResponse);
        } catch (IOException e) {
            throw new FaceException("错误的图像", e);
        }
    }

    // ==================== DJL Image 变体 ====================

    @Override
    public HeadPose predict(Image image, DetectionRectangle faceDetectionRectangle) {
        if (Objects.isNull(faceDetectionRectangle)) {
            throw new FaceException("无人脸数据");
        }
        PoseEstimator poseEstimator = null;
        try {
            poseEstimator = poseEstimatorPool.borrowObject();
            SeetaImageData imageData = new SeetaImageData(image.getWidth(), image.getHeight(), 3);
            imageData.data = ImageUtils.getMatrixBGR(image);
            SeetaRect seetaRect = Seetaface6Utils.convertToSeetaRect(faceDetectionRectangle);
            return estimatePose(poseEstimator, imageData, seetaRect);
        } catch (Exception e) {
            throw new FaceException("人脸姿态检测错误", e);
        } finally {
            PoolUtils.returnToPool(poseEstimatorPool, poseEstimator);
        }
    }

    @Override
    public HeadPose predictCropedFace(Image croppedFace) {
        PoseEstimator poseEstimator = null;
        try {
            poseEstimator = poseEstimatorPool.borrowObject();
            SeetaImageData imageData = new SeetaImageData(croppedFace.getWidth(), croppedFace.getHeight(), 3);
            imageData.data = ImageUtils.getMatrixBGR(croppedFace);
            SeetaRect seetaRect = new SeetaRect();
            seetaRect.x = 0;
            seetaRect.y = 0;
            seetaRect.width = croppedFace.getWidth();
            seetaRect.height = croppedFace.getHeight();
            return estimatePose(poseEstimator, imageData, seetaRect);
        } catch (Exception e) {
            throw new FaceException("人脸姿态检测错误", e);
        } finally {
            PoolUtils.returnToPool(poseEstimatorPool, poseEstimator);
        }
    }

    @Override
    public List<HeadPose> predict(Image image, DetectionResponse faceDetectionResponse) {
        if (Objects.isNull(faceDetectionResponse) || Objects.isNull(faceDetectionResponse.getDetectionInfoList()) || faceDetectionResponse.getDetectionInfoList().isEmpty()) {
            throw new FaceException("无人脸数据");
        }
        PoseEstimator poseEstimator = null;
        List<HeadPose> headPoseList = new ArrayList<>();
        try {
            poseEstimator = poseEstimatorPool.borrowObject();
            for (DetectionInfo detectionInfo : faceDetectionResponse.getDetectionInfoList()) {
                SeetaImageData imageData = new SeetaImageData(image.getWidth(), image.getHeight(), 3);
                imageData.data = ImageUtils.getMatrixBGR(image);
                SeetaRect seetaRect = Seetaface6Utils.convertToSeetaRect(detectionInfo.getDetectionRectangle());
                HeadPose headPose = estimatePose(poseEstimator, imageData, seetaRect);
                headPoseList.add(headPose);
            }
        } catch (Exception e) {
            throw new FaceException("人脸姿态检测错误", e);
        } finally {
            PoolUtils.returnToPool(poseEstimatorPool, poseEstimator);
        }
        return headPoseList;
    }

    // ==================== 内部方法 ====================

    /**
     * 执行姿态估计
     */
    private HeadPose estimatePose(PoseEstimator poseEstimator, SeetaImageData imageData, SeetaRect seetaRect) {
        float[] yaw = new float[1];    // 左右转头（水平旋转）
        float[] pitch = new float[1];  // 上下抬头/低头（垂直旋转）
        float[] roll = new float[1];   // 头部左右倾斜（平面旋转）
        poseEstimator.Estimate(imageData, seetaRect, yaw, pitch, roll);
        return new HeadPose(pitch[0], yaw[0], roll[0]);
    }

    @Override
    public void setFromFactory(boolean fromFactory) {
        this.fromFactory = fromFactory;
    }

    public boolean isFromFactory() {
        return fromFactory;
    }

    public PoseEstimatorPool getPoseEstimatorPool() {
        return poseEstimatorPool;
    }

    @Override
    public void close() throws Exception {
        if (fromFactory) {
            HeadPoseModelFactory.removeFromCache(config.getModelEnum());
        }
        if (Objects.nonNull(poseEstimatorPool)) {
            poseEstimatorPool.close();
        }
    }
}
