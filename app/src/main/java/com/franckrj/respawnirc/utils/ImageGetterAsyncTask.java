package com.franckrj.respawnirc.utils;

import static com.franckrj.respawnirc.utils.WebManager.imageAcceptLanguageString;
import static com.franckrj.respawnirc.utils.WebManager.imageAcceptString;
import static com.franckrj.respawnirc.utils.WebManager.userAgentString;

import android.os.AsyncTask;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class ImageGetterAsyncTask extends AsyncTask<Void, Long, String> {
    private final DrawableWrapper wrapperForDrawable;
    private final String fileDownloadPath;
    private final String fileLocalPath;
    private final boolean updateProgress;
    private final boolean setToDefaultSize;
    private final boolean scaleToSize;
    private final boolean setToDefaultAspectRatio;
    private RequestStatusChanged requestStatusChangedListener = null;

    public ImageGetterAsyncTask(DrawableWrapper newWrapper, String link, String cacheDirPath, boolean newUpdateProgress, boolean newSetToDefaultSize, boolean newScaleToSize, boolean newSetToDefaultAspectRatio) {
        wrapperForDrawable = newWrapper;
        fileDownloadPath = link;
        fileLocalPath = (cacheDirPath + "/" + Utils.imageLinkToFileName(fileDownloadPath)).replace("//", "/");
        updateProgress = newUpdateProgress;
        setToDefaultSize = newSetToDefaultSize;
        scaleToSize = newScaleToSize;
        setToDefaultAspectRatio = newSetToDefaultAspectRatio;
    }

    public DrawableWrapper getWrapperForDrawable() {
        return wrapperForDrawable;
    }

    public String getFileDownloadPath() {
        return fileDownloadPath;
    }

    public boolean getSetToDefaultSize() {
        return setToDefaultSize;
    }

    public boolean getScaleToSize() {
        return scaleToSize;
    }

    public boolean getSetToDefaultAspectRatio() {
        return setToDefaultAspectRatio;
    }

    public void setRequestStatusChangedListener(RequestStatusChanged newListener) {
        requestStatusChangedListener = newListener;
    }

    @Override
    protected String doInBackground(Void... params) {
        try {
            long lenghtOfFile = 0;
            URL url = new URL(fileDownloadPath);

            if (updateProgress) {
                HttpURLConnection conection = (HttpURLConnection) url.openConnection();
                conection.setRequestProperty("User-Agent", userAgentString);
                conection.setRequestProperty("Connection", "Keep-Alive");
                if(url.getHost().contains("jeuxvideo.com")) {
                    String cookie = Utils.buildCloudflareCookieString();
                    if(!cookie.isEmpty()) {
                        conection.setRequestProperty("Cookie", cookie);
                    }
                }
                conection.connect();
                lenghtOfFile = conection.getContentLength();
                conection.disconnect();
            }

            HttpURLConnection downloadConnection = (HttpURLConnection) url.openConnection();
            downloadConnection.setRequestProperty("Accept", imageAcceptString);
            downloadConnection.setRequestProperty("Accept-Language", imageAcceptLanguageString);
            String contentType = downloadConnection.getContentType();
            boolean responseIsAnImage = downloadConnection.getResponseCode() == HttpURLConnection.HTTP_OK &&
                    contentType != null && contentType.startsWith("image/");
            if (!responseIsAnImage) { // Sinon une page d'erreur ou de challenge anti-bot resterait en cache comme si c'était l'image.
                downloadConnection.disconnect();
                return "";
            }

            InputStream input = new BufferedInputStream(downloadConnection.getInputStream(), 8192);
            OutputStream output = new FileOutputStream(fileLocalPath);
            byte data[] = new byte[8192];
            long total = 0;
            int count;

            while ((count = input.read(data)) != -1 && !isCancelled()) {
                total += count;
                output.write(data, 0, count);

                if (lenghtOfFile > 0) {
                    publishProgress(Utils.roundToLong((total * 100.) / lenghtOfFile), lenghtOfFile);
                }
            }

            output.flush();
            output.close();
            input.close();

            if (isCancelled()) {
                File file = new File(fileLocalPath);
                //noinspection ResultOfMethodCallIgnored
                file.delete();
                return "";
            }

            return fileLocalPath;
        } catch (Exception e) {
            return "";
        }
    }

    @Override
    protected void onProgressUpdate(Long... progress) {
        if (progress.length > 1 && requestStatusChangedListener != null) {
            requestStatusChangedListener.onRequestProgress(progress[0], progress[1], this);
        }
    }

    @Override
    protected void onPostExecute(String resultFileName) {
        if (requestStatusChangedListener != null) {
            requestStatusChangedListener.onRequestFinished(resultFileName, this);
        }
        requestStatusChangedListener = null;
    }

    public interface RequestStatusChanged {
        void onRequestProgress(Long currentProgressInPercent, Long fileSize, ImageGetterAsyncTask taskThatProgress);
        void onRequestFinished(String resultFileName, ImageGetterAsyncTask taskThatIsFinished);
    }
}
