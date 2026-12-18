package com.vivek.SpringEcom.service;

import org.springframework.ai.google.genai.image.GoogleGenAiImageOptions;
import org.springframework.ai.image.ImageModel;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.image.ImageResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Base64;

@Service
public class AiImageGeneratorService {

    @Autowired
    private ImageModel imageModel;

    public byte[] generateImage(String imagePrompt) {

        GoogleGenAiImageOptions options = GoogleGenAiImageOptions.builder()
                .model("gemini-2.5-flash-image")
                .build();

        ImageResponse response = imageModel.call(new ImagePrompt(imagePrompt, options));

        String base64Image = response.getResult().getOutput().getB64Json();

        if (base64Image == null) {
            throw new IllegalStateException("Gemini returned no image data: " + response.getResult().getOutput());
        }

        return Base64.getDecoder().decode(base64Image);
    }
}