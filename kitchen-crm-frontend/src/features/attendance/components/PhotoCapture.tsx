import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Camera, CameraOff, Loader2, RefreshCw } from 'lucide-react';
import { Modal, ModalBody, ModalFooter } from '@/components/ui/Modal';
import { Button } from '@/components/ui/Button';
import {
  CAMERA_WAIT_MS,
  cameraHelp,
  cameraSupported,
  issueFromCameraError,
  myPhoneKind,
  PHOTO_SIDE,
  PICTURE_WAIT_MS,
  takePicture,
  type CameraIssue,
  type Shot,
} from '../camera';

/**
 * The photo step of a check-in or check-out: the front camera live, Take photo, then the picture
 * with Retake or go on. When the camera does not open it says how to allow it, with Try again, and
 * only then offers to go on without a photo. The camera is switched off as soon as the picture is
 * taken or the box is closed. Closing it checks nobody in or out.
 */
export const PhotoCapture: React.FC<{
  action: 'in' | 'out';
  onDone: (shot: Shot) => void;
  onClose: () => void;
}> = ({ action, onDone, onClose }) => {
  const verb = action === 'in' ? 'Check in' : 'Check out';
  const video = useRef<HTMLVideoElement | null>(null);
  const [stream, setStream] = useState<MediaStream | null>(null);
  /** The picture is moving: there is something to take. */
  const [live, setLive] = useState(false);
  const [issue, setIssue] = useState<CameraIssue | null>(null);
  const [photo, setPhoto] = useState<string | null>(null);
  /** Counts the times the camera is asked for; a new number asks again. */
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    if (!cameraSupported()) {
      setIssue('UNSUPPORTED');
      return undefined;
    }
    let over = false;
    let opened: MediaStream | null = null;
    const stop = () => opened?.getTracks().forEach((t) => t.stop());
    // The browser's question can still be answered after this: the camera then simply opens.
    const timer = setTimeout(() => {
      if (!over) {setIssue('TIMEOUT');}
    }, CAMERA_WAIT_MS);
    navigator.mediaDevices
      .getUserMedia({
        audio: false,
        video: { facingMode: 'user', width: { ideal: PHOTO_SIDE }, height: { ideal: PHOTO_SIDE } },
      })
      .then((s) => {
        clearTimeout(timer);
        opened = s;
        if (over) {
          stop();
          return;
        }
        // Taken away by the phone (a call, the camera unplugged); stopping it ourselves does not fire this.
        s.getTracks().forEach((t) => {
          t.onended = () => {
            if (!over) {setIssue('UNAVAILABLE');}
          };
          // Paused by the phone (a call, the browser in the background): nothing to take until it is back.
          t.onmute = () => {
            if (!over) {setLive(false);}
          };
          t.onunmute = () => {
            if (!over) {setLive(!!video.current?.videoWidth);}
          };
        });
        setIssue(null);
        setLive(false);
        setStream(s);
      })
      .catch((e: unknown) => {
        clearTimeout(timer);
        if (!over) {setIssue(issueFromCameraError((e as { name?: string } | null)?.name));}
      });
    return () => {
      over = true;
      clearTimeout(timer);
      stop();
    };
  }, [attempt]);

  // Opened, but no picture comes: say so, so that nobody is left waiting without a way on.
  const waiting = !!stream && !live && !photo && !issue;
  useEffect(() => {
    if (!waiting) {return undefined;}
    const timer = setTimeout(() => setIssue('UNAVAILABLE'), PICTURE_WAIT_MS);
    return () => clearTimeout(timer);
  }, [waiting]);

  // The video element comes and goes (the help, the taken picture), so it is given the camera as it appears.
  const attach = useCallback(
    (el: HTMLVideoElement | null) => {
      video.current = el;
      if (el && stream) {
        el.srcObject = stream;
        // When it will not play no picture comes, which the wait above ends.
        el.play()?.catch(() => undefined);
      }
    },
    [stream],
  );

  const askAgain = () => {
    setPhoto(null);
    setIssue(null);
    setStream(null);
    setLive(false);
    setAttempt((n) => n + 1);
  };

  const take = () => {
    const picture = video.current ? takePicture(video.current) : null;
    stream?.getTracks().forEach((t) => t.stop());
    if (picture) {
      setPhoto(picture);
    } else {
      setIssue('UNAVAILABLE');
    }
  };

  const help = issue ? cameraHelp(issue, myPhoneKind()) : null;

  return (
    <Modal
      isOpen
      onClose={onClose}
      title={help ? help.title : `Photo to ${verb.toLowerCase()}`}
      size="sm"
      closeOnOverlayClick={false}
    >
      <ModalBody>
        {help ? (
          <div className="space-y-3 text-[13.5px] text-text-700">
            <div className="flex gap-3 items-start">
              <span
                className="shrink-0 w-9 h-9 rounded-full flex items-center justify-center"
                style={{ background: 'var(--st-potential-bg)', color: 'var(--st-potential-fg)' }}
              >
                <CameraOff size={18} />
              </span>
              <p>{help.intro}</p>
            </div>
            {help.steps.length > 0 && (
              <ol className="list-decimal pl-5 space-y-1.5 text-[13px] text-text-900">
                {help.steps.map((s) => (
                  <li key={s}>{s}</li>
                ))}
              </ol>
            )}
            <p className="text-[12px] text-text-500">
              If you go on without a photo, this {action === 'in' ? 'check-in' : 'check-out'} is marked “no photo”.
            </p>
          </div>
        ) : (
          <div className="space-y-2.5">
            <div className="relative mx-auto w-full max-w-[300px] aspect-square rounded-[14px] overflow-hidden bg-black">
              {photo ? (
                <img src={photo} alt="You, just now" className="w-full h-full object-contain" />
              ) : (
                <>
                  {/* Shown like a mirror, as people expect; the picture itself is kept the right way round. */}
                  <video
                    ref={attach}
                    playsInline
                    muted
                    autoPlay
                    onPlaying={() => setLive(true)}
                    className="w-full h-full object-contain"
                    style={{ transform: 'scaleX(-1)' }}
                  />
                  {!live && (
                    <div className="absolute inset-0 flex flex-col items-center justify-center gap-2 px-6 text-center text-[12.5px] text-white">
                      <Loader2 size={20} className="animate-spin" />
                      Opening the camera… If your phone asks, tap Allow.
                    </div>
                  )}
                </>
              )}
            </div>
            <p className="text-[12px] text-text-500 text-center">
              {photo
                ? 'Is your face clear? Then go on.'
                : 'Look at the camera. The photo is kept with your attendance: only you and those who can see the register can open it.'}
            </p>
          </div>
        )}
      </ModalBody>
      <ModalFooter>
        {help ? (
          <>
            <Button variant="ghost" onClick={() => onDone({ photoIssue: issue })}>
              {verb} without photo
            </Button>
            {issue !== 'UNSUPPORTED' && (
              <Button onClick={askAgain} leftIcon={<RefreshCw size={14} />}>
                Try again
              </Button>
            )}
          </>
        ) : photo ? (
          <>
            <Button variant="ghost" onClick={askAgain} leftIcon={<RefreshCw size={14} />}>
              Retake
            </Button>
            <Button onClick={() => onDone({ photo })}>{verb}</Button>
          </>
        ) : (
          <Button onClick={take} disabled={!live} leftIcon={<Camera size={15} />}>
            Take photo
          </Button>
        )}
      </ModalFooter>
    </Modal>
  );
};
