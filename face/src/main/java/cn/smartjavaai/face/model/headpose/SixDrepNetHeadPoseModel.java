package cn.smartjavaai.face.model.headpose;

import ai.djl.modality.cv.Image;
import ai.onnxruntime.*;
import cn.smartjavaai.common.entity.DetectionInfo;
import cn.smartjavaai.common.entity.DetectionRectangle;
import cn.smartjavaai.common.entity.DetectionResponse;
import cn.smartjavaai.common.entity.face.HeadPose;
import cn.smartjavaai.common.utils.BufferedImageUtils;
import cn.smartjavaai.common.utils.FileUtils;
import cn.smartjavaai.common.utils.ImageUtils;
import cn.smartjavaai.face.config.HeadPoseConfig;
import cn.smartjavaai.face.exception.FaceException;
import cn.smartjavaai.face.factory.HeadPoseModelFactory;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.FloatBuffer;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * SixDRepNet ONNX 人脸姿态检测模型
 * <p>
 * 基于 6DRepNet 的 ONNX 模型实现人脸姿态（pitch/yaw/roll）检测。
 * 模型输出 3x3 旋转矩阵，通过后处理转换为欧拉角。
 * </p>
 * <p>
 * 预处理流程对应 Python 端的 torchvision transforms:
 * Resize(224) → CenterCrop(224) → ToTensor → Normalize(ImageNet)
 * </p>
 *
 * @author hyw
 * @date 2026/8/25
 */
@Slf4j
public class SixDrepNetHeadPoseModel implements HeadPoseModel {

    // ImageNet 归一化参数
    private static final float[] MEAN = {0.485f, 0.456f, 0.406f};
    private static final float[] STD  = {0.229f, 0.224f, 0.225f};
    private static final int INPUT_SIZE = 224;

    private OrtSession session;
    private OrtEnvironment env;

    private HeadPoseConfig config;
    private boolean fromFactory = false;

    @Override
    public void loadModel(HeadPoseConfig config) {
        if (StringUtils.isBlank(config.getModelPath())) {
            throw new FaceException("modelPath is null");
        }
        this.config = config;

        try {
            env = OrtEnvironment.getEnvironment();
            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();

            // GPU 支持需要 onnxruntime-gpu 依赖
            if (Objects.nonNull(config.getDevice()) && config.getDevice() == cn.smartjavaai.common.enums.DeviceEnum.GPU) {
                opts.addCUDA(config.getGpuId() >= 0 ? config.getGpuId() : 0);
                log.debug("SixDRepNet 使用 GPU 模式, gpuId={}", config.getGpuId());
            } else {
                log.debug("SixDRepNet 使用 CPU 模式");
            }

            session = env.createSession(config.getModelPath(), opts);
            log.info("SixDRepNet ONNX 模型已加载: {}", config.getModelPath());
        } catch (OrtException e) {
            throw new FaceException("加载 SixDRepNet ONNX 模型失败: " + config.getModelPath(), e);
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
        try {
            // 根据人脸框裁剪人脸区域
            BufferedImage croppedFace = cropFace(image, faceDetectionRectangle);
            return predictInternal(croppedFace);
        } catch (FaceException e) {
            throw e;
        } catch (Exception e) {
            throw new FaceException("人脸姿态检测错误", e);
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
        try {
            return predictInternal(croppedFace);
        } catch (FaceException e) {
            throw e;
        } catch (Exception e) {
            throw new FaceException("人脸姿态检测错误", e);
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
        List<HeadPose> headPoseList = new ArrayList<>();
        try {
            for (DetectionInfo detectionInfo : faceDetectionResponse.getDetectionInfoList()) {
                HeadPose headPose = predict(image, detectionInfo.getDetectionRectangle());
                headPoseList.add(headPose);
            }
        } catch (FaceException e) {
            throw e;
        } catch (Exception e) {
            throw new FaceException("人脸姿态检测错误", e);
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
        try {
            BufferedImage bufferedImage = ImageUtils.toBufferedImage(image);
            BufferedImage croppedFace = cropFace(bufferedImage, faceDetectionRectangle);
            return predictInternal(croppedFace);
        } catch (FaceException e) {
            throw e;
        } catch (Exception e) {
            throw new FaceException("人脸姿态检测错误", e);
        }
    }

    @Override
    public HeadPose predictCropedFace(Image croppedFace) {
        try {
            BufferedImage bufferedImage = ImageUtils.toBufferedImage(croppedFace);
            return predictInternal(bufferedImage);
        } catch (FaceException e) {
            throw e;
        } catch (Exception e) {
            throw new FaceException("人脸姿态检测错误", e);
        }
    }

    @Override
    public List<HeadPose> predict(Image image, DetectionResponse faceDetectionResponse) {
        if (Objects.isNull(faceDetectionResponse) || Objects.isNull(faceDetectionResponse.getDetectionInfoList()) || faceDetectionResponse.getDetectionInfoList().isEmpty()) {
            throw new FaceException("无人脸数据");
        }
        BufferedImage bufferedImage = ImageUtils.toBufferedImage(image);
        List<HeadPose> headPoseList = new ArrayList<>();
        try {
            for (DetectionInfo detectionInfo : faceDetectionResponse.getDetectionInfoList()) {
                HeadPose headPose = predict(bufferedImage, detectionInfo.getDetectionRectangle());
                headPoseList.add(headPose);
            }
        } catch (FaceException e) {
            throw e;
        } catch (Exception e) {
            throw new FaceException("人脸姿态检测错误", e);
        }
        return headPoseList;
    }

    // ==================== 内部方法 ====================

    /**
     * 核心推理：对已裁剪的人脸图片进行姿态预测
     *
     * @param faceImage 人脸图片（RGB 格式）
     * @return float[3]，分别为 pitch, yaw, roll（单位：度）
     */
    private HeadPose predictInternal(BufferedImage faceImage) throws OrtException {
        // 预处理
        float[] input = preprocess(faceImage);

        // 创建 ONNX 输入 tensor，形状 [1, 3, 224, 224]
        long[] shape = {1, 3, INPUT_SIZE, INPUT_SIZE};
        OnnxTensor tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(input), shape);

        // 获取输入输出名称
        String inputName = session.getInputNames().iterator().next();
        String outputName = session.getOutputNames().iterator().next();

        // 执行推理
        OrtSession.Result result = session.run(Collections.singletonMap(inputName, tensor));

        // 获取输出：旋转矩阵 [1, 3, 3]
        float[][][] rotationMatrix = (float[][][]) result.get(0).getValue();

        // 旋转矩阵 → 欧拉角
        float[] eulerRad = rotationMatrixToEuler(rotationMatrix[0]);

        // 弧度 → 度
        float pitch = (float) Math.toDegrees(eulerRad[0]);
        float yaw   = (float) Math.toDegrees(eulerRad[1]);
        float roll  = (float) Math.toDegrees(eulerRad[2]);

        tensor.close();
        result.close();

        return new HeadPose(pitch, yaw, roll);
    }

    /**
     * 预处理图像，对应 Python 的 torchvision transforms:
     * Resize(224) → CenterCrop(224) → ToTensor → Normalize
     *
     * @param img 原始 BufferedImage（RGB 格式）
     * @return float[1][3][224][224]，NCHW 格式（一维展开）
     */
    private float[] preprocess(BufferedImage img) {
        // 1. Resize: 短边缩放到 224，保持宽高比（对应 torchvision.Resize(224)）
        int origW = img.getWidth();
        int origH = img.getHeight();
        int newW, newH;
        if (origW < origH) {
            newW = INPUT_SIZE;
            newH = (int) Math.round((double) origH / origW * INPUT_SIZE);
        } else {
            newH = INPUT_SIZE;
            newW = (int) Math.round((double) origW / origH * INPUT_SIZE);
        }

        // 使用多步缩放逼近 torchvision 的抗锯齿 Resize
        java.awt.Image tmp = img.getScaledInstance(newW, newH, java.awt.Image.SCALE_AREA_AVERAGING);
        BufferedImage resized = new BufferedImage(newW, newH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = resized.createGraphics();
        g.drawImage(tmp, 0, 0, null);
        g.dispose();

        // 2. CenterCrop: 从中心裁剪 224x224
        int cropX = (newW - INPUT_SIZE) / 2;
        int cropY = (newH - INPUT_SIZE) / 2;
        BufferedImage cropped = resized.getSubimage(cropX, cropY, INPUT_SIZE, INPUT_SIZE);

        // 3. ToTensor + Normalize: HWC [0,255] → CHW [0,1] → 归一化
        float[] tensor = new float[3 * INPUT_SIZE * INPUT_SIZE];
        int idx = 0;

        for (int c = 0; c < 3; c++) {
            for (int y = 0; y < INPUT_SIZE; y++) {
                for (int x = 0; x < INPUT_SIZE; x++) {
                    int rgb = cropped.getRGB(x, y);
                    float pixel;
                    switch (c) {
                        case 0: pixel = ((rgb >> 16) & 0xFF) / 255.0f; break; // R
                        case 1: pixel = ((rgb >>  8) & 0xFF) / 255.0f; break; // G
                        case 2: pixel = ( rgb        & 0xFF) / 255.0f; break; // B
                        default: pixel = 0;
                    }
                    // ImageNet 归一化
                    tensor[idx++] = (pixel - MEAN[c]) / STD[c];
                }
            }
        }

        return tensor;
    }

    /**
     * 3x3 旋转矩阵 → 欧拉角（弧度）
     * 对应 Python utils.compute_euler_angles_from_rotation_matrices
     * <p>
     * 旋转顺序: X(pitch) → Y(yaw) → Z(roll)
     *
     * @param R 3x3 旋转矩阵
     * @return float[3]，分别为 pitch, yaw, roll（弧度）
     */
    private float[] rotationMatrixToEuler(float[][] R) {
        float sy = (float) Math.sqrt(R[0][0] * R[0][0] + R[1][0] * R[1][0]);
        boolean singular = sy < 1e-6f;

        float x, y, z;
        if (!singular) {
            x = (float) Math.atan2(R[2][1], R[2][2]);   // pitch
            y = (float) Math.atan2(-R[2][0], sy);        // yaw
            z = (float) Math.atan2(R[1][0], R[0][0]);    // roll
        } else {
            x = (float) Math.atan2(-R[1][2], R[1][1]);   // pitch
            y = (float) Math.atan2(-R[2][0], sy);         // yaw
            z = 0;                                          // roll
        }

        return new float[]{x, y, z};
    }

    /**
     * 根据人脸框从原图裁剪人脸区域
     *
     * @param image 原始图片
     * @param rect  人脸检测框
     * @return 裁剪后的人脸图片
     */
    private BufferedImage cropFace(BufferedImage image, DetectionRectangle rect) {
        int x = Math.max(0, rect.getX());
        int y = Math.max(0, rect.getY());
        int w = Math.min(rect.getWidth(), image.getWidth() - x);
        int h = Math.min(rect.getHeight(), image.getHeight() - y);
        if (w <= 0 || h <= 0) {
            throw new FaceException("人脸框区域无效");
        }
        return image.getSubimage(x, y, w, h);
    }

    @Override
    public void setFromFactory(boolean fromFactory) {
        this.fromFactory = fromFactory;
    }

    public boolean isFromFactory() {
        return fromFactory;
    }

    @Override
    public void close() throws Exception {
        if (fromFactory) {
            HeadPoseModelFactory.removeFromCache(config.getModelEnum());
        }
        if (Objects.nonNull(session)) {
            session.close();
        }
        if (Objects.nonNull(env)) {
            env.close();
        }
    }

}
