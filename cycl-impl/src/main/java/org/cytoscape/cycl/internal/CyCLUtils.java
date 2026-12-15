package org.cytoscape.cycl.internal;

import static org.lwjgl.opencl.CL10.CL_SUCCESS;

import java.nio.IntBuffer;

import org.cytoscape.cycl.CyCLException;

final class CyCLUtils {
    static void checkCLError(IntBuffer errcode) {
        checkCLError(errcode.get(errcode.position()));
    }

    static void checkCLError(int errcode, String callName) {
        if (errcode != CL_SUCCESS) {
            throw new CyCLException(String.format("OpenCL error from %s: %s", callName, getErrorName(errcode)));
        }
    }

    static void checkCLError(int errcode) {
        if (errcode != CL_SUCCESS) {
            throw new CyCLException("OpenCL error: "+getErrorName(errcode));
        }
    }

    /** The errors that are most likely to be seen, and what they usually mean */
    static String getErrorName(int errcode) {
        switch (errcode) {
            case -1: return "CL_DEVICE_NOT_FOUND [-1]";
            case -4: return "CL_MEM_OBJECT_ALLOCATION_FAILURE [-4], the device is probably out of memory";
            case -5: return "CL_OUT_OF_RESOURCES [-5], the device is out of memory or the kernel used memory outside of its buffers";
            case -6: return "CL_OUT_OF_HOST_MEMORY [-6]";
            case -11: return "CL_BUILD_PROGRAM_FAILURE [-11]";
            case -30: return "CL_INVALID_VALUE [-30]";
            case -34: return "CL_INVALID_CONTEXT [-34], a program and a buffer may be from different contexts";
            case -36: return "CL_INVALID_COMMAND_QUEUE [-36], a kernel probably used memory outside of its buffers";
            case -38: return "CL_INVALID_MEM_OBJECT [-38]";
            case -46: return "CL_INVALID_KERNEL_NAME [-46]";
            case -48: return "CL_INVALID_KERNEL [-48]";
            case -49: return "CL_INVALID_ARG_INDEX [-49], there are too many arguments";
            case -51: return "CL_INVALID_ARG_SIZE [-51], an argument has the wrong type";
            case -52: return "CL_INVALID_KERNEL_ARGS [-52], there aren't enough arguments";
            case -54: return "CL_INVALID_WORK_GROUP_SIZE [-54]";
            case -55: return "CL_INVALID_WORK_ITEM_SIZE [-55]";
            case -61: return "CL_INVALID_BUFFER_SIZE [-61], the buffer is too large for the device";
            case -1001: return "CL_PLATFORM_NOT_FOUND_KHR [-1001]";
            default: return "["+errcode+"]";
        }
    }

    private CyCLUtils() {}
}
