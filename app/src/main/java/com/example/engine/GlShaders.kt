package com.example.engine

import android.opengl.GLES20
import android.util.Log

object GlShaders {
    private const val TAG = "GlShaders"

    const val LIT_VERTEX_SHADER = """
        uniform mat4 uMVPMatrix;
        uniform mat4 uModelMatrix;
        attribute vec4 aPosition;
        attribute vec3 aNormal;
        varying vec3 vWorldPos;
        varying vec3 vWorldNormal;
        void main() {
            vec4 worldPos = uModelMatrix * aPosition;
            vWorldPos = worldPos.xyz;
            vWorldNormal = normalize(mat3(uModelMatrix) * aNormal);
            gl_Position = uMVPMatrix * aPosition;
        }
    """

    const val LIT_FRAGMENT_SHADER = """
        precision mediump float;
        uniform vec4 uColor;
        uniform vec3 uLightDir;
        uniform vec3 uLightColor;
        uniform vec3 uAmbientSky;
        uniform vec3 uAmbientGround;
        uniform vec3 uFogColor;
        uniform float uFogDensity;
        uniform vec3 uCameraPos;
        uniform float uSpecularStrength;
        uniform float uEmissiveStrength;
        varying vec3 vWorldPos;
        varying vec3 vWorldNormal;
        void main() {
            vec3 n = normalize(vWorldNormal);
            vec3 l = normalize(uLightDir);
            vec3 v = normalize(uCameraPos - vWorldPos);
            float ndl = max(dot(n, l), 0.0);
            float hemi = n.y * 0.5 + 0.5;
            vec3 ambient = mix(uAmbientGround, uAmbientSky, hemi);
            vec3 h = normalize(l + v);
            float spec = pow(max(dot(n, h), 0.0), 28.0) * uSpecularStrength;
            vec3 lit = uColor.rgb * (ambient + uLightColor * ndl) + uLightColor * spec + uColor.rgb * uEmissiveStrength;
            float dist = length(uCameraPos - vWorldPos);
            float fogFactor = clamp(1.0 - exp(-pow(dist * uFogDensity, 1.8)), 0.0, 1.0);
            vec3 finalRgb = mix(lit, uFogColor, fogFactor);
            gl_FragColor = vec4(finalRgb, uColor.a);
        }
    """

    const val SKY_VERTEX_SHADER = """
        uniform mat4 uMVPMatrix;
        attribute vec4 aPosition;
        attribute vec2 aTexCoord;
        varying vec2 vTexCoord;
        void main() {
            vTexCoord = aTexCoord;
            gl_Position = uMVPMatrix * aPosition;
        }
    """

    const val SKY_FRAGMENT_SHADER = """
        precision mediump float;
        uniform sampler2D uTexture;
        uniform vec3 uTint;
        varying vec2 vTexCoord;
        void main() {
            vec4 tex = texture2D(uTexture, vTexCoord);
            gl_FragColor = vec4(tex.rgb * uTint, 1.0);
        }
    """

    const val FLAT_VERTEX_SHADER = """
        uniform mat4 uMVPMatrix;
        attribute vec4 aPosition;
        void main() {
            gl_Position = uMVPMatrix * aPosition;
            gl_PointSize = 11.0;
        }
    """

    const val FLAT_FRAGMENT_SHADER = """
        precision mediump float;
        uniform vec4 uColor;
        void main() {
            gl_FragColor = uColor;
        }
    """

    fun linkProgram(vertexSource: String, fragmentSource: String): Int {
        val vShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vShader)
        GLES20.glAttachShader(program, fShader)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Program link failed: ${GLES20.glGetProgramInfoLog(program)}")
            GLES20.glDeleteProgram(program)
            return 0
        }
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Shader compile failed: ${GLES20.glGetShaderInfoLog(shader)}")
        }
        return shader
    }
}
